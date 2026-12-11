"""Check key reports from the exact Unicode emission functions compiled into the firmware."""
from pathlib import Path
import subprocess, tempfile
root = Path(__file__).resolve().parents[1]
source = (root / 'src/main.cpp').read_text()
begin = source.index('void hexDigit(')
end = source.index('void emitNext(', begin)
prefix = r'''
#include "receiver.hpp"
#include <vector>
#include <utility>
#include <cassert>
struct Keyboard {
  std::vector<std::pair<int,int>> frames;
  int modifier = 0, ordinary = 0;
  void pressRaw(uint8_t k){ if(k==0xe2)modifier=4; else { assert(!ordinary); ordinary=k; } frames.emplace_back(modifier,ordinary); }
  void releaseRaw(uint8_t k){ if(k==0xe2)modifier=0; else { assert(ordinary==k); ordinary=0; } frames.emplace_back(modifier,ordinary); }
} keys;
void delay(unsigned) {}
'''
suffix = r'''
int main(){
  // "你" then "好". Each character must have an independent Alt down AND Alt up report.
  typeUnicode(0x4f60);typeUnicode(0x597d);
  const uint8_t digits[][4]={{0x21,0x09,0x23,0x27},{0x22,0x26,0x24,0x07}};
  std::vector<std::pair<int,int>> expected;
  for(auto &d:digits){
    expected.emplace_back(4,0);expected.emplace_back(4,0x57);expected.emplace_back(4,0);
    for(auto x:d){expected.emplace_back(4,x);expected.emplace_back(4,0);}
    expected.emplace_back(0,0);
  }
  assert(keys.frames==expected);
}
'''
with tempfile.TemporaryDirectory() as d:
    cpp=Path(d)/'reports.cpp'
    cpp.write_text(prefix+source[begin:end]+suffix)
    exe=Path(d)/'check'
    subprocess.run(['c++','-std=c++17','-Wall','-Wextra','-Werror','-I'+str(root/'include'),str(cpp),'-o',str(exe)],check=True)
    subprocess.run([str(exe)],check=True)
print('PASS: two Unicode characters each emit a standalone Alt-down and Alt-up USB report.')
