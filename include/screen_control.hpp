#pragma once
#include <cstdint>
#include <cstddef>
namespace rx {
struct Screen {
  bool on; uint8_t percent;
  Screen(bool enabled=true,uint8_t brightness=100):on(enabled),percent(brightness){}
  bool operator==(const Screen& b) const {return on==b.on && percent==b.percent;}
  bool operator!=(const Screen& b) const {return !(*this==b);}
  uint16_t packed() const {return 0x5300 | (on?128:0) | percent;}
  static Screen unpack(uint16_t n){
    uint8_t pct=n&127;
    if((n>>8)!=0x53 || pct<1 || pct>100)return {};
    return {bool(n&128),pct};
  }
  uint16_t duty() const {return on?(uint16_t(percent)*1023u+50)/100:0;}
  static bool parse(const uint8_t* b,size_t n,Screen& out){
    if(n!=4 || b[0]!=0x53 || b[1]!=1 || b[2]>1 || b[3]<1 || b[3]>100)return false;
    out={bool(b[2]),b[3]};return true;
  }
  void report(uint8_t* b,bool saved,bool ready) const {
    b[0]=0x53;b[1]=1;b[2]=on;b[3]=percent;b[4]=(saved?1:0)|(ready?2:0);
  }
};
}
