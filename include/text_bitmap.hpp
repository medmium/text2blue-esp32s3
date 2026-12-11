#pragma once
#include <stdint.h>
#include <stddef.h>
extern "C" const uint8_t rx_screen_font[];
namespace lcdlog {
inline unsigned le16(const uint8_t* p){return p[0]+256u*p[1];}
inline const uint8_t* bitmap(const uint8_t* font,uint16_t cp){
  const unsigned n=le16(font);const auto keys=font+2,ascii=keys+2*n;
  if(cp>=32 && cp<127)return ascii+(cp-32)*16;
  const auto han=ascii+95*16;
  if(cp>=0x4e00 && cp<=0x9fff)return han+(cp-0x4e00)*32;
  unsigned a=0,b=n;
  while(a<b){unsigned m=a+(b-a)/2;if(le16(keys+2*m)<cp)a=m+1;else b=m;}
  if(a<n && le16(keys+2*a)==cp)return han+(0xa000-0x4e00+a)*32;
  static const uint8_t missing[32]={0,0,0x7f,0xfe,0x40,2,0x50,0x0a,0x48,0x12,0x44,0x22,0x42,0x42,0x41,0x82,
    0x41,0x82,0x42,0x42,0x44,0x22,0x48,0x12,0x50,0x0a,0x40,2,0x7f,0xfe,0,0};
  return missing;
}
}
