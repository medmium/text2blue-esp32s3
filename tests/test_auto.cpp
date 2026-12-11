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
 assert(q.push(c,sizeof c,1600)==AutoText::Accept);take(0x6587);take(' ');take(' ');take(' ');take('B');assert(!q.pop(u));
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
 puts("PASS: immediate text, split GBK, control filtering, disconnect, wraparound, overflow and recovery.");
}
