#include "typing_delay.hpp"
#include <cassert>
int main(){
  rx::TypingDelay t;t.load(255);assert(t.applied==4 && t.flags()==36);
  for(unsigned i=0;i<256;i++){
    uint8_t f[]={0x54,1,uint8_t(i)},v=99;
    bool ok=rx::TypingDelay::parse(f,sizeof f,v);
    assert(ok==(i>=2 && i<=30));assert(v==(ok?i:99));
    assert(!rx::TypingDelay::parse(f,2,v)); f[0]=0x53;assert(!rx::TypingDelay::parse(f,3,v));
    f[0]=0x54;f[1]=2;assert(!rx::TypingDelay::parse(f,3,v));
  }
  t.wanted=9;t.apply(100);assert(t.flags()==72 && !t.shouldSave(799));
  t.wanted=15;t.apply(700);assert(!t.shouldSave(1399) && t.shouldSave(1400));
  t.retry=true;t.lastTry=1400;assert(!t.shouldSave(6399) && t.shouldSave(6400));
  t.stored=15;assert(!t.shouldSave(8000) && t.flags()==124);
  t.wanted=30;t.apply(0xffffff00u);assert(!t.shouldSave(400) && t.shouldSave(444));
  t.load(20);assert(t.applied==20 && t.flags()==164);
}
