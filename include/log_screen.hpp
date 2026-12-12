#pragma once
#include "display_log.hpp"
#include "screen_control.hpp"
#include "display_labels.hpp"
#include "message_view.hpp"
#include "text_bitmap.hpp"
#include <stdio.h>
#include <algorithm>

namespace lcdlog {
// Each strip is pushed in one SPI transaction. No full-screen heap allocation.
constexpr unsigned W=240,H=135,MaxStrip=26;
constexpr uint16_t bg=0x0884, panel=0x10e6, ink=0xf79e, dim=0x9d36, teal=0x56d7, amber=0xfe6a, rule=0x222a;
struct Strip {
  uint16_t pixels[W*MaxStrip];
  void clear(unsigned h,uint16_t c){std::fill(pixels,pixels+h*W,c);}
  void bar(int x,int y,int w,int h,uint16_t c){
    for(int r=y;r<y+h;++r)std::fill(pixels+r*W+x,pixels+r*W+x+w,c);
  }
  int label(int x,int y,art::Label glyph,uint16_t c) {
    if(x<0 || x+glyph.width>int(W))return x;
    const unsigned stride=(glyph.width+7)/8;
    for(int r=0;r<18;++r)for(int k=0;k<glyph.width;++k)
      if(glyph.bits[r*stride+k/8]&(0x80>>(k%8)))pixels[(y+r)*W+x+k]=c;
    return x+glyph.width;
  }
  int number(int x,int y,uint32_t v,uint16_t c,unsigned pad=0) {
    char s[11];snprintf(s,sizeof s,"%0*lu",int(pad),(unsigned long)v);
    for(const char* p=s;*p;++p)x=label(x,y,art::digits[*p-'0'],c);
    return x;
  }
  int total(int x,int y,uint32_t v,uint16_t c){
    if(v<10000)return number(x,y,v,c);
    if(v<1000000)return label(number(x,y,v/1000,c),y,art::K,c);
    if(v<1000000000)return label(number(x,y,v/1000000,c),y,art::M,c);
    return label(number(x,y,v/1000000000,c),y,art::G,c);
  }
  int glyph(int x,int y,uint16_t cp,const uint8_t* font,uint16_t color){
    const auto* bits=bitmap(font,cp);const unsigned w=cp<127?8:16;
    for(unsigned r=0;r<16;++r)for(unsigned k=0;k<w;++k)
      if(bits[r*(w/8)+k/8]&(0x80>>(k%8)))pixels[(y+r)*W+x+k]=color;
    return x+w;
  }
};
inline art::Label message(Kind k) {
  switch(k){
    case Kind::WinMode:return art::WinMode;
    case Kind::UbuntuMode:return art::UbuntuMode;
    case Kind::SaveError:return art::SaveError;
    case Kind::Boot:return art::Boot;
    case Kind::Connected:return art::Connected;
    case Kind::Disconnected:return art::Disconnected;
    case Kind::Online:return art::Online;
    case Kind::Offline:return art::Offline;
    case Kind::Packet:return art::Packet;
    case Kind::Sent:return art::Sent;
    case Kind::Invalid:return art::Invalid;
    case Kind::Full:return art::Full;
    case Kind::Dropped:return art::Dropped;
  }
  return art::Boot;
}
struct Layout {
  bool header;
  unsigned bodyHeight,rows;
  Layout(uint8_t mask,unsigned lineCount){
    using S=rx::Screen;
    unsigned free=H-((mask&S::Log)?38:0)-((mask&S::Stats)?20:0);
    header=(mask&(S::Mode|S::Peer)) ||
      ((mask&S::Pages) && (mask&S::Body) && lineCount>free/16);
    bodyHeight=free-(header?26:0);
    rows=bodyHeight/16;
  }
};
template<class Push> void paint(Strip& b,const State& s,const Page& page,const uint8_t* font,Push push,uint8_t mask=rx::Screen::All){
  using S=rx::Screen;
  Layout layout(mask,page.lineCount);
  unsigned y=0;
  if(layout.header){
    b.clear(26,panel);b.bar(0,0,3,25,teal);
    if(mask&S::Mode)b.label(8,3,s.mode==rx::HostMode::Ubuntu?art::Ubuntu:art::Win,teal);
    const bool pageNumber=(mask&S::Body) && (mask&S::Pages) && page.pages>1;
    if(mask&S::Peer){
      int dot=(mask&S::Mode)?68:8;
      b.bar(dot,10,5,5,s.ble?teal:dim);
      int nameX=dot+12,limit=pageNumber?194:240;
      const char16_t* name=s.peerLabel();
      int fullWidth=0;for(auto p=name;*p;++p)fullWidth+=*p<127?8:16;
      const bool clipped=nameX+fullWidth>limit;
      for(;*name;++name){
        if(clipped && nameX+(*name<127?8:16)>limit-16)break;
        nameX=b.glyph(nameX,4,*name,font,s.ble?ink:dim);
      }
      if(clipped)b.glyph(nameX,4,0x2026,font,dim);
    }
    if(pageNumber){
      int x=b.number(196,3,page.number,dim);x=b.label(x,3,art::Slash,dim);b.number(x,3,page.pages,dim);
    }
    b.bar(0,25,W,1,rule);push(y,26,b.pixels);y+=26;
  }
  const unsigned end=y+layout.bodyHeight;
  if(mask&S::Body){
    unsigned height=std::min(17u,layout.bodyHeight/layout.rows);
    for(unsigned row=0;row<layout.rows;++row){
      b.clear(height,bg);int x=8;
      const auto& line=page.lines[row];
      for(unsigned j=0;j<line.length;++j)x=b.glyph(x,0,line.cp[j],font,ink);
      if(!row && mask==S::All && page.lineCount==1 && !line.length){
        b.clear(18,bg);b.label(8,0,art::Empty,dim);
      }
      push(y,height,b.pixels);y+=height;
    }
  }
  while(y<end){
    unsigned h=std::min(MaxStrip,end-y);b.clear(h,bg);push(y,h,b.pixels);y+=h;
  }
  const unsigned skip=s.size>2?s.size-2:0;
  for(unsigned row=0;(mask&S::Log) && row<2;++row){
    b.clear(19,bg); const auto i=skip+row;
    if(row==0)b.bar(0,0,240,1,rule);
    if(i<s.size){
      const auto& e=s.at(i);const uint32_t t=e.timeMs/1000;
      int x=b.number(6,1,t/3600%100,dim,2);x=b.label(x,1,art::Colon,dim);
      x=b.number(x,1,t/60%60,dim,2);x=b.label(x,1,art::Colon,dim);b.number(x,1,t%60,dim,2);
      const bool warn=e.kind==Kind::Invalid||e.kind==Kind::Full||e.kind==Kind::Dropped||e.kind==Kind::SaveError;
      x=b.label(71,1,message(e.kind),warn?amber:(i+1==s.size?teal:ink));
      if(e.kind==Kind::Packet||e.kind==Kind::Sent){
        x=b.number(x+4,1,e.count,ink);
        b.label(x+3,1,e.kind==Kind::Packet?art::Bytes:art::Chars,dim);
      }
    }
    push(y,19,b.pixels);y+=19;
  }
  if(!(mask&S::Stats))return;
  b.clear(20,panel);b.bar(0,0,240,1,rule);
  int x=b.label(5,1,art::Total,dim);
  x=b.total(x+5,1,s.bytes,ink);b.label(x+2,1,art::Bytes,dim);
  x=b.label(131,1,art::Sent,dim);
  x=b.total(x+4,1,s.chars,ink);b.label(x+2,1,art::Chars,dim);
  push(y,20,b.pixels);
}
}
