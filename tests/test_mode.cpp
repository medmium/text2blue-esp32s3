#include "host_mode.hpp"
#include <cassert>
#include <cstdio>
using namespace rx;
int main(){
 ModeSelection m;m.load(255);assert(m.current==HostMode::Windows);
 m.requested=HostMode::Ubuntu;assert(!m.apply(true)&&m.pending());assert(m.apply(false)&&!m.pending());assert(!m.apply(false));
 ModeSelection afterBoot;afterBoot.load(uint8_t(m.current));assert(afterBoot.current==HostMode::Ubuntu);
 assert(otherMode(HostMode::Ubuntu)==HostMode::Windows);
 BootButton b; auto step=[&](bool up,uint32_t t,Gesture e=Gesture::None){assert(b.sample(up,t)==e);};
 step(false,1);step(false,4000);step(true,4100);step(true,4140); // Held at boot, ignore through release.
 step(false,5000);step(true,5010);step(true,5050); // bounce
 step(false,6000);step(false,6040);step(true,6200);step(true,6240,Gesture::Page);
 step(false,7000);step(false,7040);step(false,8799);step(false,8800,Gesture::Toggle);step(false,9900);
 step(true,10000);step(true,10035);
 step(false,11000);step(false,11035);step(true,13000);step(true,13035,Gesture::Toggle);
 step(false,UINT32_MAX-100);step(false,UINT32_MAX-60);step(false,1800,Gesture::Toggle);
 puts("PASS: mode fallback, saved preference, deferred switch, debounce, boot hold, paging and long press.");
}
