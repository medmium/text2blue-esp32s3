#pragma once
#include <cstddef>
#include <cstdint>
namespace rx {
// Scale all legacy Unicode pauses from their 20 ms base. One unit is 1 ms
// between encoded digit transitions. Speed never changes the selected sequence.
struct TypingDelay {
  static constexpr uint8_t fast=4, legacy=20, minimum=2, maximum=30;
  static bool valid(unsigned n){return n>=minimum && n<=maximum;}
  static unsigned pause(uint8_t base,unsigned legacyMs){return (unsigned(base)*legacyMs+10)/20;}
  static bool parse(const uint8_t* b,size_t n,uint8_t& out){
    if(n!=3 || b[0]!=0x54 || b[1]!=1 || !valid(b[2]))return false;
    out=b[2];return true;
  }
  uint8_t wanted=fast, applied=fast, stored=fast;
  uint32_t changed=0, lastTry=0;
  bool retry=false;
  void load(uint8_t n){wanted=applied=stored=valid(n)?n:fast;}
  void apply(uint32_t now){
    if(wanted!=applied){applied=wanted;changed=now;retry=false;}
  }
  bool shouldSave(uint32_t now) const {
    return applied!=stored && uint32_t(now-changed)>=700 && (!retry || uint32_t(now-lastTry)>=5000);
  }
  uint8_t flags() const {
    return uint8_t((applied<<3) | ((stored==applied && applied==wanted)?4:0));
  }
};
}
