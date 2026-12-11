"""Check key reports from the exact Unicode emission functions compiled into the firmware."""
from pathlib import Path
import subprocess, tempfile
root = Path(__file__).resolve().parents[1]
source = (root / 'src/main.cpp').read_text()
begin = source.index('void hexDigit(')
end = source.index('void emitNext(', begin)
prefix = r'''
#include "receiver.hpp"
#include "host_mode.hpp"
#include "typing_delay.hpp"
#include <vector>
#include <cstdio>
#include <string>
#include <utility>
#include <cassert>
struct Keyboard {
  std::vector<std::pair<int,int>> frames;
  int modifier = 0, ordinary = 0;
  void pressRaw(uint8_t k){ if(k>=0xe0&&k<=0xe7)modifier|=1<<(k-0xe0); else { assert(!ordinary); ordinary=k; } frames.emplace_back(modifier,ordinary); }
  void releaseRaw(uint8_t k){ if(k>=0xe0&&k<=0xe7)modifier&=~(1<<(k-0xe0)); else { assert(ordinary==k); ordinary=0; } frames.emplace_back(modifier,ordinary); }
} keys;
unsigned elapsed; void delay(unsigned ms){elapsed+=ms;}
'''
suffix = r'''
int main(){
  for(uint8_t base=2;base<=30;++base){
  elapsed=0;keys.frames.clear();
  // "你" then "好". Each character must have an independent Alt down AND Alt up report.
  typeUnicode(0x4f60,0xc4e3,rx::HostMode::Windows,base,true);typeUnicode(0x597d,0xbac3,rx::HostMode::Windows,base,true);
  const uint8_t digits[][4]={{0x21,0x09,0x23,0x27},{0x22,0x26,0x24,0x07}};
  std::vector<std::pair<int,int>> expected;
  for(auto &d:digits){
    expected.emplace_back(4,0);expected.emplace_back(4,0x57);expected.emplace_back(4,0);
    for(auto x:d){expected.emplace_back(4,x);expected.emplace_back(4,0);}
    expected.emplace_back(0,0);
  }
  assert(keys.frames==expected);
  if(base==4)assert(elapsed==2*51);
  if(base==20)assert(elapsed==2*254);
  expected.clear();keys.frames.clear();elapsed=0;
  typeUnicode(0x4f60,0xc4e3,rx::HostMode::Ubuntu,base,false);typeUnicode(0x597d,0xbac3,rx::HostMode::Ubuntu,base,false);
  for(auto &d:digits){
    expected.insert(expected.end(),{{1,0},{3,0},{3,0x18},{3,0},{1,0},{0,0}});
    for(auto x:d){expected.emplace_back(0,x);expected.emplace_back(0,0);}
    expected.emplace_back(0,0x2c);expected.emplace_back(0,0);
  }
  assert(keys.frames==expected && !keys.ordinary && !keys.modifier);
  if(base==4)assert(elapsed==2*55);
  if(base==20)assert(elapsed==2*276);
  // The failing Notepad characters must use only numeric keypad usage IDs.
  for(const auto src:{0xd2bb,0xd6d0,0xb2e1,0xbac3,0xa3ac,0x80,0xfd88}){
    const uint8_t raw[]={uint8_t(src>>8),uint8_t(src)};
    uint16_t u;size_t at=0;assert(rx::next(raw+(src==128),2-(src==128),at,u));
    keys.frames.clear();elapsed=0;typeUnicode(u,src,rx::HostMode::Windows,base,false);
    const std::string serial=src==128?"0128":std::to_string(src);
    expected={{4,0}};for(char d:serial){
      expected.emplace_back(4,d=='0'?0x62:0x58+d-'0');expected.emplace_back(4,0);
    }
    expected.emplace_back(0,0);assert(keys.frames==expected);
    assert(elapsed==rx::TypingDelay::pause(base,24)+serial.size()*base*2+rx::TypingDelay::pause(base,30));
  }
  // U+4E00 twice exercises repeated identical hex digits and adjacent characters.
  for(auto mode:{rx::HostMode::Windows,rx::HostMode::Ubuntu}){
    keys.frames.clear();typeUnicode(0x4e00,0xd2bb,mode,base,false);auto one=keys.frames;
    typeUnicode(0x4e00,0xd2bb,mode,base,false);one.insert(one.end(),keys.frames.begin(),keys.frames.begin()+one.size());
    assert(keys.frames==one && !keys.ordinary && !keys.modifier);
  }
  }
}
'''
with tempfile.TemporaryDirectory() as d:
    cpp=Path(d)/'reports.cpp'
    cpp.write_text(prefix+source[begin:end]+suffix)
    exe=Path(d)/'check'
    subprocess.run(['c++','-std=c++17','-Wall','-Wextra','-Werror','-I'+str(root/'include'),str(cpp),'-o',str(exe)],check=True)
    subprocess.run([str(exe)],check=True)
print('PASS: Windows GBK decimal, legacy hex and Ubuntu reports, including repeats, euro, and all 29 speed settings.')
