#pragma once
#include "receiver.hpp"

namespace rx {
// One producer and one consumer, serialized by the firmware's short-lived mutex.
// Complete characters can leave immediately. A lone GBK lead byte never can.
struct AutoText {
  enum Result {Accept, Invalid, Full};
  uint16_t fifo[cap]{};
  size_t head=0, used=0;
  uint8_t lead=0;
  uint32_t last=0;
  bool overrun=false;
  void reset(){head=used=0;lead=0;overrun=false;}
  Result push(const uint8_t* data,size_t n,uint32_t now){
    if(!n)return Accept;
    const bool newBurst=uint32_t(now-last)>=2200;
    if(newBurst){lead=0;overrun=false;}
    last=now;
    if(overrun)return Full;
    size_t count=0;
    uint8_t carry=lead;
    for(size_t i=0;i<n;++i){
      uint8_t a=data[i];uint16_t u=0;
      if(carry){
        const uint8_t pair[]={carry,a};size_t at=0;carry=0;
        if(!next(pair,2,at,u)){lead=0;return Invalid;}
      }else if(a>=0x81 && a<=0xfe){carry=a;continue;}
      else if(a==0x80){u=0x20ac;}
      else if(a<0x80){u=a;}
      else{lead=0;return Invalid;}
      if(u=='\r'||u=='\n'||u=='\t')u=' ';
      if(u<32 || (u>=0x7f && u<0xa0)){lead=0;return Invalid;}
      if(count==cap-used){overrun=true;lead=0;return Full;}
      fifo[(head+used+count)%cap]=u;++count;
    }
    used+=count;lead=carry;return Accept;
  }
  bool pop(uint16_t& u){
    if(!used)return false;
    u=fifo[head];head=(head+1)%cap;--used;return true;
  }
};
}
