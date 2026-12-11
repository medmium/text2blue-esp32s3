#pragma once
#include <stdint.h>
#include "host_mode.hpp"

namespace lcdlog {
enum class Kind : uint8_t {Boot, Connected, Disconnected, Online, Offline, Packet, Sent, Invalid, Full, Dropped, WinMode, UbuntuMode, SaveError};
struct Entry { Kind kind; uint32_t timeMs, count; };
struct State {
  Entry rows[4]{};
  uint32_t revision=0, bytes=0, chars=0;
  uint8_t start=0, size=0;
  bool usb=false, ble=false;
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
    ble=up; add(up?Kind::Connected:Kind::Disconnected,now);
  }
  void host(bool up,uint32_t now) {
    if (usb==up) return;
    usb=up; add(up?Kind::Online:Kind::Offline,now);
  }
  void receive(uint32_t n,uint32_t now) {bytes+=n;add(Kind::Packet,now,n);}
  void key() {++chars;++revision;}
};
}
