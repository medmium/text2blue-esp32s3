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
  bool overrun=false, afterCR=false;
  void reset(){head=used=0;lead=0;overrun=false;afterCR=false;}
  Result push(const uint8_t* data,size_t n,uint32_t now){
    if(!n)return Accept;
    const bool newBurst=uint32_t(now-last)>=2200;
    if(newBurst){lead=0;overrun=false;afterCR=false;}
    last=now;
    if(overrun)return Full;
    size_t count=0;
    uint8_t carry=lead;
    bool previousCR=afterCR;
    for(size_t i=0;i<n;++i){
      uint8_t a=data[i];uint16_t u=0,encoded=a;
      if(carry){
        encoded=(uint16_t(carry)<<8)|a;
        const uint8_t pair[]={carry,a};size_t at=0;carry=0;
        if(!next(pair,2,at,u)){lead=0;return Invalid;}
      }else if(a>=0x81 && a<=0xfe){carry=a;continue;}
      else if(a==0x80){u=0x20ac;}
      else if(a<0x80){u=a;}
      else{lead=0;return Invalid;}
      const bool pairedLF=previousCR && u=='\n';
      previousCR=(u=='\r');
      if(pairedLF)continue;
      // USBHIDKeyboard maps LF to the main Enter key (usage 0x28).
      if(u=='\r')u=encoded='\n';
      if(u=='\t')u=encoded=' ';
      if((u<32 && u!='\n') || (u>=0x7f && u<0xa0)){lead=0;return Invalid;}
      if(count==cap-used){overrun=true;lead=0;return Full;}
      fifo[(head+used+count)%cap]=encoded;++count;
    }
    used+=count;lead=carry;afterCR=previousCR;return Accept;
  }
  // Store the original validated code unit once. Windows CP936 entry needs the
  // encoded bytes; Ubuntu and the optional Windows hex method need Unicode.
  bool pop(uint16_t& u,uint16_t* source=nullptr){
    if(!used)return false;
    const uint16_t raw=fifo[head];head=(head+1)%cap;--used;
    if(source)*source=raw;
    if(raw<=0xff){u=raw==0x80?0x20ac:raw;return true;}
    const uint8_t pair[]={uint8_t(raw>>8),uint8_t(raw)};
    size_t at=0;return next(pair,2,at,u);
  }
};
}
