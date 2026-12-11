#include "receiver.hpp"
#include <cassert>
#include <cstdio>
#include <vector>
#include <algorithm>
using namespace rx;
int main(){
  const uint8_t expectedMarker[]={87,171,7,1,67,72,57,49,52,49};
  assert(equal(marker,sizeof marker,expectedMarker));
  // Default advertising fits exactly. Complete 16-bit service list is in scan response.
  std::vector<uint8_t> ad={2,1,6,11,255};ad.insert(ad.end(),marker,marker+10);
  const char name[]="CH9141ESP32-S3";ad.push_back(1+strlen(name));ad.push_back(0x09);ad.insert(ad.end(),name,name+strlen(name));assert(ad.size()==31 && ad[3]==11);
  assert(4+2+20<=31);
  Inbox q;uint8_t first[]={'A',0xd6}, second[]={0xd0,'\r'};
  q.append(first,sizeof first,1000);assert(q.busy(3199));q.append(second,2,3200);
  assert(q.busy(5399) && !q.busy(5400) && check(q.data,q.used,true)==Text::OK);
  size_t i=0;uint16_t u;assert(next(q.data,q.used,i,u)&&u=='A');assert(next(q.data,q.used,i,u)&&u==0x4e2d);
  assert(next(q.data,q.used,i,u)&&u=='\r');assert(check(q.data,q.used,false)==Text::NonAscii);
  assert(check(first,sizeof first,true)==Text::Invalid);
  uint8_t euro[]={0x80,0xa2,0xe3};size_t k=0;assert(next(euro,3,k,u)&&u==0x20ac);assert(next(euro,3,k,u)&&u==0x20ac);
  uint32_t epoch=q.epoch;q.append((const uint8_t*)"tail",4,5555);
  assert(q.consume(4,epoch)&&q.used==4&&!memcmp(q.data,"tail",4));
  assert(!q.consume(1,epoch));q.clear();
  std::vector<uint8_t> batch(301,'A');batch[99]=0xd6;batch[100]=0xd0;
  for(size_t a=0;a<batch.size();a+=100)for(size_t b=a;b<std::min(a+100,batch.size());b+=20)
    q.append(batch.data()+b,std::min(size_t(20),std::min(a+100,batch.size())-b),uint32_t(1500*(a/100)));
  assert(q.used==301 && !memcmp(batch.data(),q.data,q.used) && check(q.data,q.used,true)==Text::OK);
  assert(check((const uint8_t*)"\x1b",1,true)==Text::Control);q.clear();
  std::vector<uint8_t> big(cap,'x');q.append(big.data(),cap,0);q.append(first,2,10);
  assert(q.overflow && q.used==cap && !q.consume(1,q.epoch));q.clear();
  q.append(first,2,UINT32_MAX-200);assert(q.busy(100) && !q.busy(2300));
  assert(hexUsage(0)==0x27 && hexUsage(1)==0x1e && hexUsage(9)==0x26 && hexUsage(10)==4 && hexUsage(15)==9);
  assert(validName((const uint8_t*)"CH9141中文",12));assert(!validName((const uint8_t*)"CH9141\xc0\x80",8));
  Config c;c.setName("CH9141ESP32-S3");assert(c.write(init,sizeof init)==Config::Initialized);
  uint8_t image[180],chunk[20];assert(c.read(chunk)==0);
  auto get=[&](){assert(c.write(query,sizeof query)==Config::Queried);for(int a=0;a<180;a+=20)assert(c.read(image+a)==20);assert(c.read(chunk)==0);};
  auto stage=[&](size_t step){Config::Result r=Config::Ignored;for(size_t a=0;a<180;a+=step)r=c.write(image+a,std::min(step,180-a));return r;};
  for(size_t step: {size_t(1),size_t(20),size_t(180)}){
    get();image[0]=2;memset(image+5,0,20);memset(image+95,0,20);
    memcpy(image+5,"CH9141Desk",10);memcpy(image+95,"CH9141Desk",10);image[179]=checksum(image);
    assert(stage(step)==Config::Staged);assert(c.write(commit,sizeof commit)==Config::Committed);
    assert(!strcmp(c.newName,"CH9141Desk"));assert(c.write(commit,sizeof commit)==Config::Ignored);
  }
  get();image[0]=2;image[179]^=1;assert(stage(20)==Config::Ignored);assert(c.write(commit,sizeof commit)==Config::Ignored);
  get();image[0]=2;c.write(image,17);c.reset();assert(c.write(commit,sizeof commit)==Config::Ignored);
  puts("PASS: GAP marker, GBK, MTU and 100-byte boundaries, buffer/epoch/overflow, HID digits, rename/read/commit.");
}
