#include "log_screen.hpp"
#include <cassert>
#include <cstdio>
#include <vector>
#include <fstream>
#include <iterator>
#include <cstring>
using namespace lcdlog;

int main(int argc,char** argv){
 std::ifstream file("assets/receiver-text.fnt",std::ios::binary);
 std::vector<uint8_t> font{std::istreambuf_iterator<char>(file),{}};
 assert(font.size()>670000 && font.size()==2+2*le16(font.data())+95*16+(0xa000-0x4e00+le16(font.data()))*32);
 Message m; const uint8_t first[]={0xbf},next[]={0xe7,0xc6,0xc1,0xcd,0xa8,' ','A','B','C','1','2','3'};
 m.ingest(first,1,1);assert(!m.visible().lines[0].length);
 m.ingest(next,sizeof next,2);
 auto page=m.visible();
 assert(page.lines[0].length==10 && page.lines[0].cp[0]==0x8de8 && page.lines[0].cp[2]==0x901a);
 const uint8_t invalid[]={'Z',0x7f};assert(!m.ingest(invalid,2,3));assert(m.visible().lines[0].length==10);
 const uint8_t nl[]={'\r','\n','a','\t','b'};m.ingest(nl,sizeof nl,4);
 assert(m.size==2 && m.visible().lines[1].cp[1]==' ');
 uint8_t cc='Z';m.ingest(&cc,1,2300);assert(m.size==1 && m.visible().lines[0].cp[0]=='Z');
 m.boundary(); m.ingest(first,1,2400);m.boundary();m.ingest(&cc,1,2401);
 assert(m.visible().lines[0].length==1 && !m.lead);
 std::vector<uint8_t> many(28*105,'X');m.ingest(many.data(),many.size(),9000);
 assert(m.size==96 && m.pages()==32 && m.visible().number==32);m.previous();assert(m.visible().number==31);
 for(unsigned i=0;i<31;++i)m.previous();
 assert(m.visible().number==32);
 uint8_t wide[]={0xbf,0xe7}; m.ingest(wide,2,11300);
 for(int i=0;i<42;++i)m.ingest(wide,2,11301);
 assert(m.size==4 && m.visible().lines[2].length==1);
 m.previous();assert(m.visible().number==1 && m.visible().lines[0].length==14);
 assert(bitmap(font.data(),'A')!=bitmap(font.data(),0x4e2d));
 assert(memcmp(bitmap(font.data(),0x4e2d),bitmap(font.data(),0x6587),32)!=0);
 State s;
 s.add(Kind::Boot,0);s.host(true,1300);s.host(true,1400);
 s.link(true,2010);s.link(true,2050);
 const uint8_t named[]={0x4e,1,'X','1',' ',0xca,0xd6,0xbb,0xfa},badName[]={0x4e,1,0x81};
 assert(PeerName::decode(named,sizeof named,s.peer));
 assert(!PeerName::decode(badName,sizeof badName,s.peer));
 assert(std::u16string(s.peerLabel())==u"X1 手机");
 s.receive(1,3000);s.receive(12,3040);
 assert(s.size==4 && s.at(3).kind==Kind::Packet && s.at(3).count==13);
 for(int i=0;i<10;i++)s.key();
 s.add(Kind::Sent,4480,10);assert(s.chars==10 && s.bytes==13);
 assert(s.size==4 && s.at(0).kind==Kind::Online);
 Strip b;std::vector<uint16_t> img(W*H);
 auto render=[&](){
   unsigned nextY=0;
   paint(b,s,page,font.data(),[&](unsigned y,unsigned h,uint16_t* pixels){
     assert(y==nextY && h<=MaxStrip && y+h<=H);
     std::copy(pixels,pixels+h*W,img.begin()+W*y);nextY+=h;
   });
   assert(nextY==H);
   assert(img[0]==teal && img[10*W+68]==(s.ble?teal:dim));
   unsigned x=80;
   for(auto p=s.peerLabel();*p;++p){
     const auto* glyph=bitmap(font.data(),*p);
     unsigned w=*p<127?8:16;
     for(unsigned r=0;r<16;r++)for(unsigned k=0;k<w;k++){
       bool set=glyph[r*(w/8)+k/8]&(0x80>>(k%8));
       assert(img[(4+r)*W+x+k]==(set?(s.ble?ink:dim):panel));
     }
     x+=w;
   }
 };
 render();
 if(argc==2){FILE* f=fopen(argv[1],"wb");assert(f);fprintf(f,"P6\n%u %u\n255\n",W,H);
    for(auto c:img){fputc(((c>>11)&31)*255/31,f);fputc(((c>>5)&63)*255/63,f);fputc((c&31)*255/31,f);}fclose(f);}
 s.receive(5,UINT32_MAX-200);s.receive(7,150);
 assert(s.at(3).count==12);
 s.receive(1,2550);assert(s.at(3).count==1);
 s.host(false,2600);s.link(false,2601);s.add(Kind::Dropped,2602);
 assert(!s.ble && !s.usb && s.at(3).kind==Kind::Dropped);
 assert(!s.peer.text[0] && std::u16string(s.peerLabel())==u"未连接");
 s.chars=s.bytes=UINT32_MAX;s.add(Kind::Packet,UINT32_MAX,UINT32_MAX);render();
 for(auto k:{Kind::Invalid,Kind::Full,Kind::Disconnected,Kind::Offline,Kind::Dropped,Kind::Sent}){
   s.add(k,5000,100);render();
 }
 // Check each combination paints the entire display, including newly uncovered strips.
 for(unsigned mask=0;mask<=rx::Screen::All;++mask){
   Layout layout(mask,10);assert(layout.rows>=3 && layout.rows<=8);
   Message sample;std::string lines="A\nB\nC\nD\nE\nF\nG\nH\nI\nJ";
   sample.ingest(reinterpret_cast<const uint8_t*>(lines.data()),lines.size(),1);
   auto frame=sample.visible(layout.rows);unsigned y=0;
   paint(b,s,frame,font.data(),[&](unsigned pos,unsigned height,uint16_t* pixels){
     assert(y==pos && height<=MaxStrip && y+height<=H);
     std::copy(pixels,pixels+height*W,img.begin()+y*W);y+=height;
   },mask);
   assert(y==H);
   if(mask==0)assert(std::all_of(img.begin(),img.end(),[](uint16_t c){return c==bg;}));
   if(mask==rx::Screen::Body){
     assert(!layout.header && layout.rows==8 && frame.lines[0].cp[0]=='C');
     assert(std::all_of(img.begin(),img.end(),[](uint16_t c){return c==bg || c==ink;}));
     sample.previous(layout.rows);assert(sample.visible(layout.rows).lines[0].cp[0]=='A');
   }
 }
 Message framed;const uint8_t a='A',z='Z';
 framed.ingest(&a,1,0,true);framed.ingest(&z,1,3000,true);
 assert(framed.visible().lines[0].length==2);framed.boundary();framed.ingest(&a,1,3001,true);
 assert(framed.visible().lines[0].length==1);
 puts("PASS: display history, coalescing, counters, link badges, wraparound and rendered strip bounds.");
}
