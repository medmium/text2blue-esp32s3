#pragma once
#include "receiver.hpp"
#include <algorithm>

namespace lcdlog {
// 28 halfwidth cells per line, up to eight lines on screen. Only decoded text enters the buffer.
struct Line { uint16_t cp[28]{}; uint8_t length=0, cells=0; };
struct Page { Line lines[8]{}; unsigned number=1,pages=1,lineCount=1; };
struct Message {
  static constexpr unsigned capacity=96;
  Line lines[capacity]{};
  unsigned first=0,size=1,back=0;
  uint32_t revision=0,last=0;
  uint8_t lead=0;
  bool sawCR=false,fresh=true;
  void boundary(){fresh=true;lead=0;sawCR=false;}
  void clear(){first=0;size=1;back=0;lines[0]={};lead=0;sawCR=false;}
  void newline(){
    if(size==capacity){first=(first+1)%capacity;--size;}
    lines[(first+size)%capacity]={};++size;
  }
  void append(uint16_t u){
    if(u=='\n' && sawCR){sawCR=false;return;}
    sawCR=(u=='\r');
    if(sawCR||u=='\n'){newline();return;}
    if(u=='\t')u=' ';
    unsigned w=u<127?1:2;
    if(lines[(first+size-1)%capacity].cells+w>28)newline();
    auto& line=lines[(first+size-1)%capacity];
    line.cp[line.length++]=u;line.cells+=w;
  }
  template<class Put> static bool decode(const uint8_t* b,size_t n,uint8_t& carry,Put put){
    for(size_t i=0;i<n;++i){
      uint16_t u=b[i];
      if(carry){
        uint8_t pair[]={carry,b[i]};size_t at=0;carry=0;
        if(!rx::next(pair,2,at,u))return false;
      }else if(u>=0x81 && u<=0xfe){carry=b[i];continue;}
      else if(u==0x80)u=0x20ac;
      else if(u>127)return false;
      if((u<32 && u!='\r' && u!='\n' && u!='\t') || (u>=127 && u<160))return false;
      put(u);
    }
    return true;
  }
  bool ingest(const uint8_t* b,size_t n,uint32_t now,bool framed=false){
    if(!n)return true;
    const bool restart=fresh || (!framed && uint32_t(now-last)>=2200);
    last=now;
    uint8_t old=restart?0:lead,check=old;
    if(!decode(b,n,check,[](uint16_t){})){lead=0;if(restart)fresh=true;return false;}
    if(restart)clear();
    fresh=false;back=0;
    decode(b,n,old,[this](uint16_t cp){append(cp);});lead=old;
    ++revision;return true;
  }
  unsigned pages(unsigned rows=3) const{return (size+rows-1)/rows;}
  void previous(unsigned rows=3){if(pages(rows)>1){back=(back+1)%pages(rows);++revision;}}
  Page visible(unsigned rows=3) const {
    Page p;p.lineCount=size;p.pages=pages(rows);p.number=p.pages-std::min(back,p.pages-1);
    // The live view follows the last screenful. Previous pages never skip any line.
    unsigned end=size-rows*(p.pages-p.number),begin=end>rows?end-rows:0;
    for(unsigned i=begin;i<end;++i)p.lines[i-begin]=lines[(first+i)%capacity];
    return p;
  }
};
}
