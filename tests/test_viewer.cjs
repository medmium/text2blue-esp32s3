// Local test for the file actually shipped to the user. No device or network.
const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const html=fs.readFileSync(require('node:path').join(__dirname,'../windows/receiver.html'),'utf8');
const elements=new Map(),get=id=>{if(!elements.has(id))elements.set(id,{value:'',disabled:false,textContent:''});return elements.get(id)};
const env={TextDecoder,TextEncoder,Uint8Array,setTimeout,clearTimeout,document:{getElementById:get},navigator:{serial:{}},window:{confirm:()=>true}};
let api=vm.runInNewContext(html.match(/<script>([\s\S]*?)<\/script>/)[1]+
 '\n;({decodeFrame,state,deliver, controls, setupMethod:(w)=>{methodReady=true;writer=w;}, run:async(w,cmd)=>{writer=w;return await ask(cmd)}})',env);
assert.equal(api.decodeFrame('DATA 3 4 41D6D00D').text,'A中\n');
assert.equal(api.decodeFrame('DATA 998 6 BDE7C3E60D0A').text,'界面\n');
assert.throws(()=>api.decodeFrame('DATA 1 3 41DD'));
assert.throws(()=>api.decodeFrame('DATA 1 1 D6'));
api.state('STATUS 7 8192 1 1 READY');assert.match(get('status').textContent,/缓冲已满/);
api.state('STATUS 8 0 0 0 READY');assert.match(get('status').textContent,/手机未连接/);
(async()=>{const reply=await api.run({write:async data=>{assert.equal(new TextDecoder().decode(data),'READ\n');api.deliver('RX1 DATA 9 2 D6D0');}},'READ');
assert.equal(api.decodeFrame(reply).text,'中');
let cmds=[];api.setupMethod({write:async bytes=>{
 const c=new TextDecoder().decode(bytes).trim();cmds.push(c);
 api.deliver(c==='WININPUT HEX'?'RX1 WININPUT HEX':c==='WININPUT GBK'?'RX1 BUSY':'RX1 WININPUT HEX');
}});
get('winMethod').value='HEX';await get('applyMethod').onclick();assert.deepEqual(cmds,['WININPUT HEX']);
assert.match(get('status').textContent,/已保存/);
cmds=[];get('winMethod').value='GBK';await get('applyMethod').onclick();assert.deepEqual(cmds,['WININPUT GBK','WININPUT']);
assert.equal(get('winMethod').value,'HEX');assert.match(get('status').textContent,/稍后/);
console.log('PASS: Windows viewer frame, GBK, CRLF, partial packet, overflow, STATUS, READ transport.');})().catch(e=>{console.error(e);process.exit(1)});
