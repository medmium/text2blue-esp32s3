#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEAdvertising.h>
#include <Preferences.h>
#include <USB.h>
#include <USBCDC.h>
#include <USBHIDKeyboard.h>
#include "esp_gap_ble_api.h"
#include "auto_text.hpp"
#include "display_log.hpp"
#include "typing_delay.hpp"
#ifdef RX_GEEK_LCD
#include "geek_panel.hpp"
#include "screen_control.hpp"
#include "log_screen.hpp"
#endif
#include <BLESecurity.h>

#ifndef CONFIG_IDF_TARGET_ESP32S3
#error This target requires ESP32-S3 native USB OTG.
#endif
#if ARDUINO_USB_MODE != 0 || ARDUINO_USB_CDC_ON_BOOT != 0
#error Use the platformio.ini TinyUSB settings.
#endif
namespace {
uint32_t pairPin;
BLESecurity security;
class Pairing : public BLESecurityCallbacks {
  uint32_t onPassKeyRequest() override {return pairPin;}
  void onPassKeyNotify(uint32_t) override {}
  bool onConfirmPIN(uint32_t) override {return false;}
  bool onSecurityRequest() override {return true;}
  void onAuthenticationComplete(esp_ble_auth_cmpl_t) override {}
} pairing;
USBCDC port;
USBHIDKeyboard keys;
Preferences prefs;
BLEAdvertising* adv=nullptr;
SemaphoreHandle_t mx;
struct Guard { Guard(){xSemaphoreTake(mx,portMAX_DELAY);} ~Guard(){xSemaphoreGive(mx);} };
rx::Inbox box; // Independent snapshot for optional USB preview.
rx::AutoText outgoing;
rx::Config config;
lcdlog::State timeline; // Access under mx; display I/O always runs outside the mutex.
uint32_t linkEpoch=0, typedInBatch=0;
rx::ModeSelection modes; // Both the button and USB management commands run on loop().
rx::BootButton bootButton;
bool modeSaved=true;
rx::TypingDelay timing;
bool winHex=false; // Optional legacy mode for hosts without Chinese CP936. Loop thread only.
void serviceTiming(){
  const auto now=millis();uint8_t value;
  {Guard g;timing.apply(now);if(!timing.shouldSave(now))return;value=timing.applied;}
  bool ok=prefs.putUChar("key_delay",value)==1;
  {Guard g;if(ok)timing.stored=value;timing.retry=!ok;timing.lastTry=now;}
}
#ifdef RX_GEEK_LCD
GeekPanel display;
bool screenReady=false,visible=false; // main loop only
rx::Screen desired,applied;
bool detailedRead=false;
uint8_t paintedModules=rx::Screen::All;
uint32_t messageRemaining=0;
bool savedScreen=true,reportedReady=false; // BLE snapshots under mx
lcdlog::Message screenText;
lcdlog::Page paintedPage;
uint32_t drawnTextRevision=0;
lcdlog::Strip screenStrip;
lcdlog::State painted;
uint32_t frames=0;
void serviceDisplay(bool force,uint8_t modules){
  if(!screenReady || (!visible && !force))return;
  const auto now=millis();
  static uint32_t lastDraw=0;
  if(!force && uint32_t(now-lastDraw)<160)return;
  lcdlog::State copy;lcdlog::Page page;uint32_t revision;
  {Guard g;
    timeline.host(bool(USB),now);
    if(!force && modules==paintedModules && painted.revision==timeline.revision && drawnTextRevision==screenText.revision)return;
    copy=timeline;page=screenText.visible(lcdlog::Layout(modules,screenText.size).rows);revision=screenText.revision;
  }
  bool ok=true;
  lcdlog::paint(screenStrip,copy,page,rx_screen_font,[&](unsigned y,unsigned h,uint16_t* buf){
    if(ok)ok=display.stripe(y,h,buf);
  },modules);
  if(!ok){display.brightness(0);screenReady=false;Guard g;reportedReady=false;return;}
  paintedModules=modules;paintedPage=page;drawnTextRevision=revision;painted=copy;++frames;lastDraw=now;
}
void applyScreen(bool first=false){
  rx::Screen next,current;bool saved;
  {Guard g;next=desired;current=applied;saved=savedScreen;}
  static uint32_t lastAttempt=0;
  if(!first && next==current && (saved || millis()-lastAttempt<5000))return;
  if(next.modules!=current.modules){Guard g;screenText.back=0;}
  if(screenReady){
    if(next.on && !visible){
      serviceDisplay(true,next.modules);
      if(screenReady)screenReady=display.power(true);
      visible=screenReady;
    }else if(!next.on && visible){
      display.brightness(0);screenReady=display.power(false);visible=false;
    }
    display.brightness(screenReady?next.duty():0);
  }
  // Defaults are reproducible without an NVS entry. Store subsequent changes atomically.
  if(!first && (next!=current || !saved)){
    lastAttempt=millis();saved=prefs.putUShort("screen",next.packed())==2;
  }
  {Guard g;applied=next;savedScreen=saved;reportedReady=screenReady;}
}
#endif
void applyMode(){
  {Guard g;
    if(!modes.apply(outgoing.used!=0))return;
    timeline.mode=modes.current;
    timeline.add(modes.current==rx::HostMode::Ubuntu?lcdlog::Kind::UbuntuMode:lcdlog::Kind::WinMode,millis());
  }
  // A mode change is infrequent. Never write NVS in a BLE callback or inside the lock.
  modeSaved=prefs.putUChar("host_mode",uint8_t(modes.current))==1;
  if(!modeSaved){Guard g;timeline.add(lcdlog::Kind::SaveError,millis());}
}
void serviceButton(){
  const auto action=bootButton.sample(digitalRead(0)!=LOW,millis());
  if(action==rx::Gesture::Toggle)modes.requested=rx::otherMode(modes.requested);
#ifdef RX_GEEK_LCD
  if(action==rx::Gesture::Page){Guard g;if(applied.modules&rx::Screen::Body)screenText.previous(lcdlog::Layout(applied.modules,screenText.size).rows);}
#endif
}
char bleName[21]="CH9141ESP32-S3";
bool needAdv=false,saveName=false,renameTail=false;
int active=-1;
uint8_t snap[rx::cap];
size_t snapLen=0;
uint32_t snapRev=0;
const char* lastResult="READY";

void announce(){
  char name[21];{Guard g;memcpy(name,bleName,21);}
  esp_ble_gap_set_device_name(name);
  BLEAdvertisementData ad,resp;
  ad.setFlags(0x06);
  ad.setManufacturerData(std::string((const char*)rx::marker,sizeof rx::marker));
  if(strlen(name)<=14) ad.setName(name); else ad.setShortName("CH9141S3");
  resp.addData(std::string("\x03\x03\xf0\xff",4));
  resp.setName(name);
  adv->setAdvertisementData(ad);adv->setScanResponseData(resp);
  adv->start();
}
class Server:public BLEServerCallbacks{
  void onConnect(BLEServer* s,esp_ble_gatts_cb_param_t* p)override{
    const int id=p->connect.conn_id;bool refuse=false;
    {Guard g;if(active!=-1)refuse=true;else {active=id;++linkEpoch;typedInBatch=0;timeline.link(true,millis());box.clear();outgoing.reset();config.reset();renameTail=false;lastResult="READY";}}
    if(refuse)s->disconnect(id);
    else esp_ble_set_encryption(p->connect.remote_bda,ESP_BLE_SEC_ENCRYPT_MITM);
  }
  void onDisconnect(BLEServer*,esp_ble_gatts_cb_param_t* p)override{
    Guard g;if(active!=p->disconnect.conn_id)return;
    #ifdef RX_GEEK_LCD
    screenText.boundary();detailedRead=false;messageRemaining=0;
#endif
    active=-1;++linkEpoch;typedInBatch=0;timeline.link(false,millis());box.clear();outgoing.reset();config.reset();renameTail=false;needAdv=true;
  }
} serverCallbacks;
class Data:public BLECharacteristicCallbacks{
  void onWrite(BLECharacteristic* ch,esp_ble_gatts_cb_param_t* p)override{
    std::string data=ch->getValue();const uint8_t* b=(const uint8_t*)data.data();
    Guard g;if(active!=p->write.conn_id)return;
    if(renameTail && data.size()==2 && b[0]==0x31 && b[1]==0x08){renameTail=false;return;}
    renameTail=false;
    if(data.empty())return;
    const uint32_t now=millis();
    if((box.used || box.overflow) && uint32_t(now-box.last)>=2200)box.clear();
    box.append(b,data.size(),now);
    timeline.receive(data.size(),now);
#ifdef RX_GEEK_LCD
    screenText.ingest(b,data.size(),now,messageRemaining!=0);
    messageRemaining-=std::min(size_t(messageRemaining),data.size());
#endif
    if(!USB){outgoing.reset();typedInBatch=0;timeline.add(lcdlog::Kind::Dropped,now);lastResult="USB_OFFLINE";return;}
    const auto r=outgoing.push(b,data.size(),now);
    if(r==rx::AutoText::Invalid)timeline.add(lcdlog::Kind::Invalid,now);
    if(r==rx::AutoText::Full)timeline.add(lcdlog::Kind::Full,now);
    lastResult=r==rx::AutoText::Invalid?"INVALID_TEXT":r==rx::AutoText::Full?"QUEUE_FULL":"RECEIVED";
  }
} dataCallbacks;
class Settings:public BLECharacteristicCallbacks{
  void onRead(BLECharacteristic* c,esp_ble_gatts_cb_param_t* p)override{
    uint8_t buf[20]{};size_t n=0;
    {Guard g;if(active==p->read.conn_id && p->read.offset==0)n=config.read(buf);}
    c->setValue(buf,n);
  }
  void onWrite(BLECharacteristic* c,esp_ble_gatts_cb_param_t* p)override{
    auto data=c->getValue();Guard g;if(active!=p->write.conn_id)return;
    if(config.write((const uint8_t*)data.data(),data.size())==rx::Config::Committed){
      memcpy(bleName,config.newName,sizeof bleName);saveName=true;renameTail=true;
    }
  }
} configCallbacks;
#ifdef RX_GEEK_LCD
class ScreenControl:public BLECharacteristicCallbacks{
  void onRead(BLECharacteristic* c,esp_ble_gatts_cb_param_t* p)override{
    uint8_t b[6];size_t length=0;
    {Guard g;if(active==p->read.conn_id && p->read.offset==0){
       length=detailedRead?6:5;detailedRead=false;
     }
     applied.report(b,savedScreen && applied==desired,reportedReady);b[4]|=timing.flags();b[5]=applied.modules;}
    c->setValue(b,length);
  }
  void onWrite(BLECharacteristic* c,esp_ble_gatts_cb_param_t* p)override{
    auto bytes=c->getValue();
    const auto* frame=reinterpret_cast<const uint8_t*>(bytes.data());
    if(bytes.size()==2 && frame[0]==0x53 && frame[1]==2){
      Guard g;if(active==p->write.conn_id)detailedRead=true;return;
    }
    if(bytes.size()==6 && frame[0]==0x4d && frame[1]==2){
      uint32_t length=uint32_t(frame[2])|(uint32_t(frame[3])<<8)|(uint32_t(frame[4])<<16)|(uint32_t(frame[5])<<24);
      Guard g;if(length && active==p->write.conn_id){screenText.boundary();messageRemaining=length;}return;
    }
    lcdlog::PeerName peer;
    if(lcdlog::PeerName::decode((const uint8_t*)bytes.data(),bytes.size(),peer)){
      Guard g;if(active==p->write.conn_id){timeline.peer=peer;++timeline.revision;}return;
    }
    uint8_t delayMs;
    if(rx::TypingDelay::parse((const uint8_t*)bytes.data(),bytes.size(),delayMs)){
      Guard g;if(active==p->write.conn_id)timing.wanted=delayMs;return;
    }
    Guard g;if(active==p->write.conn_id)rx::Screen::parse(frame,bytes.size(),desired);
  }
} screenControl;
#endif
const char* snapshot(){
  Guard g;
  if(box.overflow)return "OVERFLOW";
  if(!box.used)return "EMPTY";
  if(box.busy(millis()))return "BUSY";
  memcpy(snap,box.data,box.used);snapLen=box.used;snapRev=box.rev;
  return nullptr;
}
void hexDigit(uint8_t digit,uint8_t base){
  // Use the number row after keypad Plus so modern Notepad does not interpret
  // a numeric keypad sequence as a decimal Alt code.
  uint8_t k=rx::hexUsage(digit);
  keys.pressRaw(k);delay(base);keys.releaseRaw(k);delay(base);
}
// Chinese Windows accepts the two incoming CP936 bytes as a decimal Alt code.
void typeGbk(uint16_t encoded,uint8_t base){
  uint8_t digits[5],n=0;
  do{digits[n++]=encoded%10;encoded/=10;}while(encoded);
  // Only the CP936 euro alias is a single non-ASCII byte. Select ANSI for it.
  if(n<5)digits[n++]=0;
  keys.pressRaw(0xe2);delay(rx::TypingDelay::pause(base,24));
  while(n){
    const uint8_t d=digits[--n],k=d?uint8_t(0x58+d):0x62;
    keys.pressRaw(k);delay(base);keys.releaseRaw(k);delay(base);
  }
  keys.releaseRaw(0xe2);delay(rx::TypingDelay::pause(base,30));
}
// Fixed text entry sequences. Always finish a character in the mode it started in.
void typeUnicode(uint16_t u,uint16_t encoded,rx::HostMode mode,uint8_t base,bool legacyHex){
  if(mode==rx::HostMode::Ubuntu){
    keys.pressRaw(0xE0);keys.pressRaw(0xE1);delay(base); // Left Ctrl and Shift
    keys.pressRaw(0x18);delay(base);keys.releaseRaw(0x18);delay(rx::TypingDelay::pause(base,12)); // U
    keys.releaseRaw(0xE1);keys.releaseRaw(0xE0);delay(base);
    for(int shift=12;shift>=0;shift-=4)hexDigit((u>>shift)&15,base);
    // Space commits the GTK/IBus preedit without sending Enter to a prompt.
    keys.pressRaw(0x2c);delay(base);keys.releaseRaw(0x2c);delay(rx::TypingDelay::pause(base,24));
    return;
  }
  if(!legacyHex){typeGbk(encoded,base);return;}
  // Optional Windows Alt+keypad-plus.
  // Arduino ESP32 2.x press(KEY_LEFT_ALT) changes the modifier locally
  // but passes usage 0 to pressRaw(), so no separate report is sent.
  keys.pressRaw(0xE2);delay(rx::TypingDelay::pause(base,24));
  keys.pressRaw(0x57);delay(base);keys.releaseRaw(0x57);delay(base);
  for(int shift=12;shift>=0;shift-=4)hexDigit((u>>shift)&15,base);
  keys.releaseRaw(0xE2);delay(rx::TypingDelay::pause(base,30));
}
void emitNext(){
  uint16_t u,encoded;uint32_t session,link;
  {
    Guard g;
    if(!outgoing.used)return;
    if(!USB){outgoing.reset();typedInBatch=0;timeline.add(lcdlog::Kind::Dropped,millis());lastResult="USB_OFFLINE";return;}
    if(!outgoing.pop(u,&encoded))return;
    session=box.epoch;link=linkEpoch;
  }
  // No BLE lock is held while HID waits for the host. One character per loop.
  if(u<127){keys.press(uint8_t(u));delay(8);keys.releaseAll();delay(8);}
  else typeUnicode(u,encoded,modes.current,timing.applied,winHex);
  {Guard g;
    if(link==linkEpoch && USB){
      timeline.key();++typedInBatch;
      if(!outgoing.used && !outgoing.lead){
        timeline.add(lcdlog::Kind::Sent,millis(),typedInBatch);typedInBatch=0;
      }
    }
    if(box.epoch==session && !outgoing.used && !outgoing.lead && !outgoing.overrun && !strcmp(lastResult,"RECEIVED"))lastResult="TYPED";}
}
void command(const char* line){
  if(!strcmp(line,"WININPUT") || !strcmp(line,"WININPUT GBK") || !strcmp(line,"WININPUT HEX")){
    if(line[8]){
      bool next=!strcmp(line+9,"HEX"),busy;
      {Guard g;busy=outgoing.used!=0 || outgoing.lead!=0;}
      if(busy){port.println("RX1 BUSY");return;}
      if(next!=winHex){
        if(prefs.putUChar("win_hex",next?1:0)!=1){port.println("RX1 SAVE_ERROR");return;}
        winHex=next;
      }
    }
    port.printf("RX1 WININPUT %s\n",winHex?"HEX":"GBK");return;
  }
  if(!strcmp(line,"TIMING")){
    Guard g;port.printf("RX1 TIMING %u %s\n",unsigned(timing.applied),(timing.flags()&4)?"SAVED":"VOLATILE");return;
  }
  if(!strcmp(line,"MODE") || !strcmp(line,"MODE UBUNTU") || !strcmp(line,"MODE WINDOWS")){
    if(line[4])modes.requested=!strcmp(line+5,"UBUNTU")?rx::HostMode::Ubuntu:rx::HostMode::Windows;
    applyMode();
    port.printf("RX1 MODE %s %s\n",rx::modeName(modes.current),
      modes.pending()?rx::modeName(modes.requested):(modeSaved?"SAVED":"VOLATILE"));
    return;
  }
#ifdef RX_GEEK_LCD
  if(!strcmp(line,"LCDMODULES")){
    port.printf("RX1 LCDMODULES %u %u %s\n",unsigned(applied.modules),unsigned(paintedModules),savedScreen?"SAVED":"VOLATILE");return;
  }
  if(!strcmp(line,"LCDPEER")){
    if(!screenReady || !visible){port.println("RX1 LCD OFF");return;}
    if(!(paintedModules&rx::Screen::Peer)){port.println("RX1 LCDPEER HIDDEN");return;}
    port.print("RX1 LCDPEER ");
    for(auto cp=painted.peerLabel();*cp;++cp)port.printf("%04X",unsigned(*cp));
    port.println();return;
  }
  if(!strcmp(line,"SCREEN")){
    port.printf("RX1 SCREEN %s %u %lu %s %s %lu\n",visible?"ON":"OFF",unsigned(applied.percent),
      (unsigned long)display.actualDuty(),savedScreen?"SAVED":"VOLATILE",screenReady?"READY":"ERROR",(unsigned long)frames);return;
  }
  if((!strcmp(line,"LCDPAGE") || !strcmp(line,"LCD")) && screenReady && !visible){port.println("RX1 LCD OFF");return;}
  if(!strcmp(line,"LCDPAGE")){
    // Explicit local USB query for the glyphs in the last completed frame.
    if(!screenReady){port.println("RX1 LCD ERROR");return;}
    if(!(paintedModules&rx::Screen::Body)){port.println("RX1 LCDPAGE HIDDEN");return;}
    port.printf("RX1 LCDPAGE %u/%u",paintedPage.number,paintedPage.pages);
    unsigned rows=lcdlog::Layout(paintedModules,paintedPage.lineCount).rows;
    for(unsigned i=0;i<rows;++i){const auto& row=paintedPage.lines[i];
      port.write(' ');for(unsigned i=0;i<row.length;++i)port.printf("%04X",(unsigned)row.cp[i]);
    }
    port.write('\n');return;
  }
  if(!strcmp(line,"LCD")){
    // This snapshot was actually sent to SPI. Never return a PIN or message content.
    if(!screenReady){port.println("RX1 LCD ERROR");return;}
    port.printf("RX1 LCD %dx%d %lu %u %u %lu %lu",240,135,
      (unsigned long)frames,(unsigned)painted.usb,(unsigned)painted.ble,
      (unsigned long)painted.bytes,(unsigned long)painted.chars);
    for(unsigned i=0;i<painted.size;++i){
      const auto& e=painted.at(i);
      port.printf(" %u/%lu",unsigned(e.kind),(unsigned long)e.count);
    }
    port.print("\n");return;
  }
#endif
  if(!strcmp(line,"PIN")){port.printf("RX1 PIN %06u\n",(unsigned)pairPin);return;}
  if(!strcmp(line,"STATUS")){
    unsigned rev;size_t n;bool o,connected;const char* result;{Guard g;result=lastResult;rev=box.rev;n=box.used;o=box.overflow;connected=active!=-1;}
    port.printf("RX1 STATUS %u %u %u %u %s\n",rev,(unsigned)n,o,connected,result);return;
  }
  if(!strcmp(line,"READ")){
    const char* err=snapshot();if(err){port.printf("RX1 %s\n",err);return;}
    port.printf("RX1 DATA %u %u ",(unsigned)snapRev,(unsigned)snapLen);
    constexpr char h[]="0123456789ABCDEF";char chunk[128];
    for(size_t i=0;i<snapLen;){
      size_t n=std::min(size_t(64),snapLen-i);
      for(size_t j=0;j<n;j++){uint8_t v=snap[i+j];chunk[2*j]=h[v>>4];chunk[2*j+1]=h[v&15];}
      if(port.write((const uint8_t*)chunk,2*n)!=2*n){port.print("\n");return;}i+=n;
    }port.print("\n");return;
  }
  if(!strncmp(line,"CLEAR ",6)){
    char* end=nullptr;const char* start=line+6;unsigned long ver=strtoul(start,&end,10);
    bool ok=false;{Guard g;if(end!=start && *end==0 && box.rev==ver){box.clear();ok=true;}}
    port.println(ok?"RX1 CLEARED":"RX1 CHANGED");return;
  }
  port.println("RX1 BAD_COMMAND");
}
void servicePort(){
  static char line[48];static size_t n=0;static bool reject=false;
  for(int limit=0;limit<96 && port.available();limit++){
    int b=port.read();if(b<0)break;
    if(b=='\n'){if(!reject){line[n]=0;command(line);}n=0;reject=false;}
    else if(b!='\r'){if(b<32||b>126||n==sizeof(line)-1)reject=true;else if(!reject)line[n++]=(char)b;}
  }
}
}
void setup(){
  mx=xSemaphoreCreateMutex();configASSERT(mx);
  timeline.add(lcdlog::Kind::Boot,millis());
  pinMode(0,INPUT_PULLUP);
  bootButton.sample(digitalRead(0)!=LOW,millis());
  prefs.begin("text2blue",false);modes.load(prefs.getUChar("host_mode",0));
  winHex=prefs.getUChar("win_hex",0)==1;
  timing.load(prefs.getUChar("key_delay",rx::TypingDelay::fast));
  timeline.mode=modes.current;
  String name=prefs.getString("name",bleName);
  if(rx::validName((const uint8_t*)name.c_str(),name.length()))strlcpy(bleName,name.c_str(),sizeof bleName);
  config.setName(bleName);
  USB.productName("Text2Blue S3");port.begin();port.setTxTimeoutMs(250);keys.begin();USB.begin();
#ifdef RX_GEEK_LCD
  desired=applied=rx::Screen::unpack(prefs.getUShort("screen",0));
  screenReady=display.init();applyScreen(true);
#endif
  BLEDevice::init(bleName);BLEDevice::setMTU(23);
  pairPin=prefs.getUInt("pairpin",0);
  if(pairPin<100000 || pairPin>999999){
    pairPin=100000u+esp_random()%900000u;prefs.putUInt("pairpin",pairPin);
  }
  security.setStaticPIN(pairPin);
  security.setAuthenticationMode(ESP_LE_AUTH_REQ_SC_MITM_BOND);
  security.setRespEncryptionKey(ESP_BLE_ENC_KEY_MASK | ESP_BLE_ID_KEY_MASK);
  uint8_t only=ESP_BLE_ONLY_ACCEPT_SPECIFIED_AUTH_ENABLE;
  esp_ble_gap_set_security_param(ESP_BLE_SM_ONLY_ACCEPT_SPECIFIED_SEC_AUTH,&only,sizeof only);
  BLEDevice::setSecurityCallbacks(&pairing);
  auto s=BLEDevice::createServer();s->setCallbacks(&serverCallbacks);
  auto svc=s->createService(BLEUUID((uint16_t)0xfff0));
  auto data=svc->createCharacteristic(BLEUUID((uint16_t)0xfff2),BLECharacteristic::PROPERTY_WRITE|BLECharacteristic::PROPERTY_WRITE_NR);
  auto cfg=svc->createCharacteristic(BLEUUID((uint16_t)0xfff3),BLECharacteristic::PROPERTY_READ|BLECharacteristic::PROPERTY_WRITE);
  data->setAccessPermissions(ESP_GATT_PERM_WRITE_ENC_MITM);
  cfg->setAccessPermissions(ESP_GATT_PERM_READ_ENC_MITM | ESP_GATT_PERM_WRITE_ENC_MITM);
  data->setCallbacks(&dataCallbacks);cfg->setCallbacks(&configCallbacks);
#ifdef RX_GEEK_LCD
  auto screen=svc->createCharacteristic(BLEUUID("db6494f1-1a9d-4d42-a9f7-98b173dd5261"),BLECharacteristic::PROPERTY_READ|BLECharacteristic::PROPERTY_WRITE);
  screen->setAccessPermissions(ESP_GATT_PERM_READ_ENC_MITM | ESP_GATT_PERM_WRITE_ENC_MITM);
  screen->setCallbacks(&screenControl);
#endif
  svc->start();
  adv=BLEDevice::getAdvertising();announce();
}
void loop(){
  bool restart,save;char name[21];
  {Guard g;restart=needAdv;needAdv=false;save=saveName;saveName=false;memcpy(name,bleName,sizeof name);}
  if(save)prefs.putString("name",name);
  if(restart)announce();
  servicePort();serviceButton();applyMode();serviceTiming();emitNext();
#ifdef RX_GEEK_LCD
  applyScreen();serviceDisplay(false,applied.modules);
#endif
  delay(2);
}
