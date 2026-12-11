#pragma once
#include <stdint.h>

namespace rx {
enum class HostMode : uint8_t {Windows=0,Ubuntu=1};
inline HostMode storedMode(uint8_t n){return n==1?HostMode::Ubuntu:HostMode::Windows;}
inline const char* modeName(HostMode m){return m==HostMode::Ubuntu?"UBUNTU":"WINDOWS";}
inline HostMode otherMode(HostMode m){return m==HostMode::Ubuntu?HostMode::Windows:HostMode::Ubuntu;}

struct ModeSelection {
  HostMode current=HostMode::Windows, requested=HostMode::Windows;
  void load(uint8_t stored){current=requested=storedMode(stored);}
  bool pending() const {return current!=requested;}
  bool apply(bool busy){
    if(busy || !pending())return false;
    current=requested;return true;
  }
};

enum class Gesture {None,Page,Toggle};
struct BootButton {
  bool raw=true,stable=true,armed=false,fired=false,initialized=false;
  uint32_t changed=0,pressed=0;
  Gesture sample(bool up,uint32_t now){
    if(!initialized){initialized=true;raw=stable=up;changed=now;armed=up;return Gesture::None;}
    if(raw!=up){raw=up;changed=now;}
    if(stable!=raw && uint32_t(now-changed)>=35){
      stable=raw;
      if(!stable){pressed=changed;fired=false;}
      else{
        if(!armed){armed=true;return Gesture::None;}
        if(!fired)return uint32_t(changed-pressed)>=1800?Gesture::Toggle:Gesture::Page;
      }
    }
    if(armed && !stable && !raw && !fired && uint32_t(now-pressed)>=1800){
      fired=true;return Gesture::Toggle;
    }
    return Gesture::None;
  }
};
}
