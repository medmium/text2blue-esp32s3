#include "auto_text.hpp"
#include <cassert>
#include <vector>
#include <cstdio>
using namespace rx;
int main(){
 AutoText q;uint16_t u;auto take=[&](uint16_t expected){assert(q.pop(u)&&u==expected);};
 uint8_t a[]={'A',0xd6},b[]={0xd0,0xce},c[]={0xc4,'\r','\t','\n','B'};
 assert(q.push(a,sizeof a,10)==AutoText::Accept);take('A');assert(!q.pop(u));
 assert(q.push(b,sizeof b,1510)==AutoText::Accept);take(0x4e2d);assert(!q.pop(u));
 assert(q.push(c,sizeof c,1600)==AutoText::Accept);take(0x6587);take('\n');take(' ');take('\n');take('B');assert(!q.pop(u));
 // Leading and trailing breaks, Android CR, Windows CRLF, and repeated blank lines.
 const uint8_t multi[]={'\r','A','\r','\r',0xd6,0xd0,'\r','\n','\r','\n','\n'};
 for(size_t split=0;split<=sizeof multi;split++){
   q.reset();assert(q.push(multi,split,1610)==AutoText::Accept);
   assert(q.push(multi+split,sizeof multi-split,1611)==AutoText::Accept);
   for(uint16_t expected:std::vector<uint16_t>{'\n','A','\n','\n',0x4e2d,'\n','\n','\n'})take(expected);
   assert(!q.pop(u));
 }
 uint8_t cr='\r',lf='\n',invalid[]={'A',27};
 q.push(&cr,1,1620);take(lf);assert(q.push(invalid,2,1621)==AutoText::Invalid);
 q.push(&lf,1,1622);assert(!q.pop(u)); // Rejected packets cannot change CRLF state.
 q.push(&cr,1,1623);take(lf);q.reset();q.push(&lf,1,1624);take(lf);
 q.push(&cr,1,1625);take(lf);q.push(&lf,1,3825);take(lf);
 uint8_t bad[]={'Z',27},badTrail[]={0x81,0x7f};
 assert(q.push(bad,2,1700)==AutoText::Invalid && !q.pop(u));
 assert(q.push(badTrail,2,1701)==AutoText::Invalid && !q.pop(u));
 uint8_t x='x';q.push(a+1,1,UINT32_MAX-700);q.push(b,1,300);take(0x4e2d);
 q.push(a+1,1,400);q.push(&x,1,3000);take(x);
 q.push(a+1,1,3100);q.reset();q.push(&x,1,3101);take(x);
 std::vector<uint8_t> big(cap,'x');assert(q.push(big.data(),cap,4000)==AutoText::Accept);
 assert(q.push(&x,1,4001)==AutoText::Full);take(x);assert(q.push(&x,1,4200)==AutoText::Full);
 for(size_t i=1;i<cap;i++){take(x);}assert(!q.pop(u));assert(q.push(&x,1,6600)==AutoText::Accept);take(x);
 uint8_t euro=0x80;q.push(&euro,1,6602);take(0x20ac);assert(!q.pop(u));
 // Every supported pair survives split writes without normalizing the original CP936 bytes.
 for(unsigned hi=0x81;hi<=0xfe;++hi)for(unsigned lo=0x40;lo<=0xfe;++lo){
   uint8_t pair[]={uint8_t(hi),uint8_t(lo)};size_t at=0;uint16_t check,raw;
   if(!next(pair,2,at,check))continue;
   assert(q.push(pair,1,7000)==AutoText::Accept && q.push(pair+1,1,7001)==AutoText::Accept);
   assert(q.pop(u,&raw) && u==check && raw==(hi<<8|lo));
 }
 puts("PASS: immediate text, split GBK, control filtering, disconnect, wraparound, overflow and recovery.");
}
