#include <initializer_list>
#include "screen_control.hpp"
#include <cassert>
int main(){
  rx::Screen original,out;
  assert(rx::Screen::unpack(0)==original);
  for(unsigned p=1;p<=100;p++)for(unsigned on=0;on<2;on++){
    uint8_t b[5]={0x53,1,(uint8_t)on,(uint8_t)p,0};
    assert(rx::Screen::parse(b,4,out));
    assert(rx::Screen::unpack(out.packed())==out);
    assert(on?(out.duty()>0 && out.duty()<=1023):out.duty()==0);
    out.report(b,true,true);assert(b[4]==3);
  }
  for(auto b:{0,1,2,3}){
    uint8_t m[4]={0x53,1,1,50};m[b]=255;
    assert(!rx::Screen::parse(m,4,out));
  }
  assert(!rx::Screen::parse(nullptr,0,out));
  assert(rx::Screen::unpack(0x5381)==rx::Screen(true,1,63));
  for(unsigned mask=0;mask<64;++mask){
    uint8_t mod[]={0x53,2,0,37,uint8_t(mask)};
    assert(rx::Screen::parse(mod,sizeof mod,out) && out==rx::Screen(false,37,mask));
    assert(rx::Screen::unpack(out.packed())==out);
    uint8_t legacy[]={0x53,1,1,12};
    assert(rx::Screen::parse(legacy,4,out) && out==rx::Screen(true,12,mask));
  }
  uint8_t bad[]={0x53,2,1,50,64};
  assert(!rx::Screen::parse(bad,5,out));
}
