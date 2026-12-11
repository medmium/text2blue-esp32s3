#pragma once
#include <Arduino.h>
#include <driver/spi_master.h>
#include <initializer_list>
#include <cstring>

class GeekPanel {
  static constexpr int dc=8, rst=9, light=7;
  spi_device_handle_t handle=nullptr;
  bool send(bool data,const uint8_t* bytes,size_t n){
    if(!handle)return false;
    digitalWrite(dc,data?HIGH:LOW);
    spi_transaction_t tx{}; tx.length=n*8;
    if(n<=sizeof(tx.tx_data)){tx.flags=SPI_TRANS_USE_TXDATA;memcpy(tx.tx_data,bytes,n);}
    else tx.tx_buffer=bytes;
    return spi_device_polling_transmit(handle,&tx)==ESP_OK;
  }
  bool cmd(uint8_t c,std::initializer_list<uint8_t> data={}){
    return send(false,&c,1) && (!data.size()||send(true,data.begin(),data.size()));
  }
 public:
  bool init(){
    pinMode(light,OUTPUT);digitalWrite(light,LOW);
    if(!ledcSetup(0,5000,10))return false;
    ledcWrite(0,0);ledcAttachPin(light,0);
    pinMode(dc,OUTPUT);pinMode(rst,OUTPUT);
    digitalWrite(rst,HIGH);delay(10);digitalWrite(rst,LOW);delay(20);digitalWrite(rst,HIGH);delay(120);
    spi_bus_config_t bus{};
    bus.sclk_io_num=12;bus.mosi_io_num=11;bus.miso_io_num=-1;
    bus.quadhd_io_num=bus.quadwp_io_num=-1;
    bus.data4_io_num=bus.data5_io_num=bus.data6_io_num=bus.data7_io_num=-1;
    bus.max_transfer_sz=240*26*2;
    if(spi_bus_initialize(SPI2_HOST,&bus,SPI_DMA_CH_AUTO)!=ESP_OK)return false;
    spi_device_interface_config_t device{};device.clock_speed_hz=26000000;device.mode=0;
    device.spics_io_num=10;device.queue_size=1;
    if(spi_bus_add_device(SPI2_HOST,&device,&handle)!=ESP_OK)return false;
    if(!cmd(0x11))return false;
    delay(120);
    if(!cmd(0x3a,{0x55}) || !cmd(0x36,{0x60}) ||
       !cmd(0xb2,{12,12,0,0x33,0x33}) || !cmd(0xb7,{0x35}) ||
       !cmd(0xbb,{0x19}) || !cmd(0xc0,{0x2c}) || !cmd(0xc2,{1}) ||
       !cmd(0xc3,{0x12}) || !cmd(0xc4,{0x20}) || !cmd(0xc6,{0x0f}) ||
       !cmd(0xd0,{0xa4,0xa1}) || !cmd(0x21) || !cmd(0x13) || !cmd(0x28))return false;
    return true;
  }
  bool power(bool on){return cmd(on?0x29:0x28);}
  void brightness(uint16_t duty){ledcWrite(0,duty);}
  uint32_t actualDuty(){return ledcRead(0);}
  bool stripe(unsigned y,unsigned h,uint16_t* pixels){
    unsigned top=y+53,bot=top+h-1; // ST7789 landscape RAM window is offset (40,53).
    if(!cmd(0x2a,{0,40,1,23}) || !cmd(0x2b,{uint8_t(top>>8),uint8_t(top),uint8_t(bot>>8),uint8_t(bot)}) ||
       !cmd(0x2c))return false;
    for(unsigned i=0;i<240*h;++i)pixels[i]=__builtin_bswap16(pixels[i]);
    return send(true,reinterpret_cast<const uint8_t*>(pixels),240*h*2);
  }
};
