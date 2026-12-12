#pragma once
#include <cstdint>
#include <cstddef>
namespace rx {
struct Screen {
  enum Module : uint8_t { Mode=1, Peer=2, Body=4, Pages=8, Log=16, Stats=32, All=63 };
  bool on; uint8_t percent,modules;
  Screen(bool enabled=true,uint8_t brightness=100,uint8_t mask=All):on(enabled),percent(brightness),modules(mask){}
  bool operator==(const Screen& b) const {return on==b.on && percent==b.percent && modules==b.modules;}
  bool operator!=(const Screen& b) const {return !(*this==b);}
  uint16_t packed() const {return 0xc000 | (uint16_t(modules)<<8) | (on?128:0) | percent;}
  static Screen unpack(uint16_t n){
    uint8_t pct=n&127;
    if(pct<1 || pct>100)return {};
    if((n>>8)==0x53)return {bool(n&128),pct}; // Legacy brightness record.
    if((n&0xc000)!=0xc000)return {};
    return {bool(n&128),pct,uint8_t((n>>8)&All)};
  }
  uint16_t duty() const {return on?(uint16_t(percent)*1023u+50)/100:0;}
  static bool parse(const uint8_t* b,size_t n,Screen& out){
    if(n!=4 && n!=5)return false;
    if(b[0]!=0x53 || b[2]>1 || b[3]<1 || b[3]>100)return false;
    if(n==4 && b[1]==1){out.on=b[2];out.percent=b[3];return true;}
    if(n==5 && b[1]==2 && b[4]<=All){out={bool(b[2]),b[3],b[4]};return true;}
    return false;
  }
  void report(uint8_t* b,bool saved,bool ready) const {
    b[0]=0x53;b[1]=1;b[2]=on;b[3]=percent;b[4]=(saved?1:0)|(ready?2:0);
  }
};
}
