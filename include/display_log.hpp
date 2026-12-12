#pragma once
#include <stdint.h>
#include "host_mode.hpp"
#include "receiver.hpp"

namespace lcdlog {
enum class Kind : uint8_t {Boot, Connected, Disconnected, Online, Offline, Packet, Sent, Invalid, Full, Dropped, WinMode, UbuntuMode, SaveError};
struct Entry { Kind kind; uint32_t timeMs, count; };
struct PeerName {
  char16_t text[19]{};
  static bool decode(const uint8_t* frame,size_t n,PeerName& out){
    if(n<3 || n>20 || frame[0]!=0x4e || frame[1]!=1)return false;
    PeerName value;size_t i=2,len=0;
    while(i<n){
      uint16_t cp;
      if(!rx::next(frame,n,i,cp) || cp<32 || (cp>=127 && cp<160))return false;
      value.text[len++]=cp;
    }
    out=value;return true;
  }
};
struct State {
  Entry rows[4]{};
  uint32_t revision=0, bytes=0, chars=0;
  uint8_t start=0, size=0;
  bool usb=false, ble=false;
  PeerName peer;
  const char16_t* peerLabel() const {return !ble?u"未连接":peer.text[0]?peer.text:u"已连接";}
  rx::HostMode mode=rx::HostMode::Windows;
  const Entry& at(unsigned i) const { return rows[(start+i)%4]; }
  void add(Kind kind,uint32_t now,uint32_t count=0) {
    ++revision;
    if(size && count) {
      Entry& prev=rows[(start+size-1)%4];
      if(prev.kind==kind && uint32_t(now-prev.timeMs)<1500) {
        prev.count+=count; prev.timeMs=now; return;
      }
    }
    if(size==4){start=(start+1)%4;--size;}
    rows[(start+size)%4]={kind,now,count}; ++size;
  }
  void link(bool up,uint32_t now) {
    if (ble==up) return;
    ble=up;peer={};add(up?Kind::Connected:Kind::Disconnected,now);
  }
  void host(bool up,uint32_t now) {
    if (usb==up) return;
    usb=up; add(up?Kind::Online:Kind::Offline,now);
  }
  void receive(uint32_t n,uint32_t now) {bytes+=n;add(Kind::Packet,now,n);}
  void key() {++chars;++revision;}
};
}
