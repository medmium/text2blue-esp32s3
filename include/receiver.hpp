#pragma once
#include <stdint.h>
#include <stddef.h>
#include <string.h>

namespace rx {
constexpr uint8_t marker[]={0x57,0xab,7,1,'C','H','9','1','4','1'};
constexpr uint8_t init[]={6,0,9,0,0x80,0x25,0,0,8,1,0,0xae};
constexpr uint8_t query[]={1,0,2,1,1};
constexpr uint8_t commit[]={4,0,2,0,0};
constexpr size_t cap=8192;
template<size_t N> inline bool equal(const uint8_t* p,size_t n,const uint8_t (&a)[N]) {
  return n==N && !memcmp(p,a,N);
}
struct Inbox {
  uint8_t data[cap]{}; size_t used=0; uint32_t rev=1, epoch=1, last=0; bool overflow=false;
  void clear(){used=0;overflow=false;++rev;++epoch;}
  void append(const uint8_t *p,size_t n,uint32_t now){
    if(!n)return;
    ++rev;last=now;
    if(overflow || n>cap-used){overflow=true;return;}
    memcpy(data+used,p,n);used+=n;
  }
  bool busy(uint32_t now)const{return used && uint32_t(now-last)<2200;}
  bool consume(size_t n,uint32_t e){
    if(e!=epoch || n>used || overflow)return false;
    memmove(data,data+n,used-n);used-=n;++rev;++epoch;return true;
  }
};
inline uint8_t checksum(const uint8_t *p){uint8_t s=0;for(int i=3;i<179;++i)s+=p[i];return s;}
inline bool validName(const uint8_t *p,size_t n){
  if(n<6 || n>20 || memcmp(p,"CH9141",6))return false;
  for(size_t i=6;i<n;){
    uint8_t a=p[i++];
    if(a<0x80){if(a<0x20||a==0x7f)return false;continue;}
    unsigned k=a>=0xc2&&a<=0xdf?1:a>=0xe0&&a<=0xef?2:a>=0xf0&&a<=0xf4?3:0;
    if(!k || i+k>n)return false;
    uint8_t b=p[i];
    if((a==0xe0&&b<0xa0)||(a==0xed&&b>=0xa0)||(a==0xf0&&b<0x90)||(a==0xf4&&b>=0x90))return false;
    while(k--) if((p[i++]&0xc0)!=0x80)return false;
  }
  return true;
}
// Compatibility image for the fields used by this APK. No real CH9141 hardware registers.
struct Config {
  uint8_t image[180]{},incoming[180]{}; size_t readAt=0,count=0; bool reading=false,staged=false;
  char newName[21]{};
  void reset(){readAt=count=0;reading=staged=false;newName[0]=0;}
  void setName(const char* name){
    memset(image,0,sizeof image);
    const size_t n=strlen(name)>20?20:strlen(name);
    memcpy(image+5,name,n);memcpy(image+95,name,n);image[179]=checksum(image);
  }
  size_t read(uint8_t* out){
    if(!reading || readAt>=sizeof image)return 0;
    memcpy(out,image+readAt,20);readAt+=20;return 20;
  }
  enum Result{Ignored,Initialized,Queried,Staged,Committed};
  Result write(const uint8_t *p,size_t n){
    if(!n)return Ignored;
    if(!count && equal(p,n,init)){reset();return Initialized;}
    if(!count && equal(p,n,query)){reset();reading=true;return Queried;}
    if(!count && equal(p,n,commit)){
      if(!staged)return Ignored;
      staged=false;setName(newName);return Committed;
    }
    if(!count){if(!reading || readAt!=180 || p[0]!=2)return Ignored;reading=false;staged=false;}
    if(n>sizeof incoming-count){reset();return Ignored;}
    memcpy(incoming+count,p,n);count+=n;
    if(count!=sizeof incoming)return Ignored;
    count=0;size_t len=0;while(len<20 && incoming[5+len])++len;
    if(incoming[179]!=checksum(incoming)||memcmp(incoming+5,incoming+95,20)||!validName(incoming+5,len))return Ignored;
    memcpy(newName,incoming+5,len);newName[len]=0;staged=true;return Staged;
  }
};
static const uint16_t gbk[]={
#include "gbk_table.inc"
};
static_assert(sizeof(gbk)/sizeof(*gbk)==126*190,"GBK map size");
inline bool next(const uint8_t* p,size_t n,size_t& i,uint16_t& u){
  if(i>=n)return false;
  uint8_t a=p[i++]; if(a<0x80){u=a;return true;}
  if(a==0x80){u=0x20ac;return true;} // Windows CP936 euro alias
  if(a<0x81 || a>0xfe || i>=n)return false;
  uint8_t b=p[i++];
  if(b<0x40 || b==0x7f || b>0xfe)return false;
  u=gbk[(a-0x81)*190 + b-0x40-(b>0x7f)];return u!=0;
}
enum class Text {OK,NonAscii,Invalid,Control};
inline Text check(const uint8_t* p,size_t n,bool hex){
  size_t i=0;while(i<n){uint16_t u;if(!next(p,n,i,u))return Text::Invalid;
    if(u=='\r'||u=='\n'||u=='\t')continue;
    if(u<32 || (u>=0x7f&&u<0xa0))return Text::Control;
    if(!hex && u>126)return Text::NonAscii;
  }return Text::OK;
}
inline uint8_t hexUsage(uint8_t n){return n<10?(n?0x1D+n:0x27):0x04+n-10;}
}
