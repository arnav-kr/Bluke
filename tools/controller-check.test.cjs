const test = require('node:test')
const assert = require('node:assert/strict')
const vm = require('node:vm')
const fs = require('node:fs')
const html=fs.readFileSync(require.resolve('./controller-check.html'),'utf8')
test('receiver accepts only matching collections, routes by report and resets on detach', async()=>{
  const byId={}, groups={}, reports=[]
  let now=0, timeout, hide
  const document={
    addEventListener(_,fn){hide=fn},
    getElementById:id=>byId[id]??={},
    querySelectorAll:key=>groups[key]??=Array.from({length:key==='progress'||key==='label output'?2:3},()=>({}))
  }
  let chosen
  const hid={requestDevice:async()=>[chosen],addEventListener(){}}
  vm.runInNewContext(html.split('<script>')[1].split('</script>')[0],{document,performance:{now:()=>now},setTimeout:fn=>{timeout=fn},clearTimeout:()=>{timeout=null},window:{addEventListener(){}},navigator:{hid}})
  const pad={
    collections:[{usagePage:1,usage:5,inputReports:[{reportId:3,items:[{reportSize:8,reportCount:10}]}],outputReports:[]}],
    async open(){this.opened=true}, async close(){this.opened=false},
    addEventListener(_,fn){this.receive=fn},removeEventListener(){},
    async sendReport(id,data){reports.push([id,...data])}
  }
  chosen=pad
  await byId.pad.onclick()
  assert.equal(pad.opened,undefined)
  pad.collections[0].inputReports[0].items[0].reportCount=14
  await byId.pad.onclick()
  assert.equal(byId.weak.disabled,true)
  byId.measure.onclick()
  for(now of [100,120,1100,1120,2100,2120,3100,3120,4100,4120]){
    pad.receive({device:pad,reportId:3,data:new DataView(new ArrayBuffer(14))})
  }
  timeout()
  assert.match(byId.timing.textContent,/10 reports.*980 ms/)
  assert.match(byId.padStatus.textContent,/Older/)
  byId.measure.onclick()
  document.hidden=true
  hide()
  assert.equal(timeout,null)
  document.hidden=false
  byId.measure.onclick()
  byId.close.onclick()
  assert.equal(timeout,null)
  assert.equal(byId.measure.disabled,true)
  pad.collections[0].inputReports[0].items[0].reportCount=16
  pad.collections[0].outputReports.push({reportId:5,items:[{reportSize:8,reportCount:3}]})
  await byId.pad.onclick()
  assert.equal(pad.opened,true)
  assert.match(byId.padStatus.textContent,/Trigger pressure supported/)
  const data=new DataView(new ArrayBuffer(16))
  data.setUint8(14,128)
  data.setUint8(15,255)
  pad.receive({device:pad,reportId:3,data})
  assert.deepEqual(groups.progress.map(x=>x.value),[128,255])
  await byId.weak.onclick()
  await byId.strong.onclick()
  assert.deepEqual(reports,[[5,100,0,20],[5,0,210,20]])
  const gyro={...pad,opened:false,collections:[{usagePage:0xff00,usage:6,inputReports:[{reportId:6}]}]}
  chosen=gyro
  await byId.motion.onclick()
  const frame=new DataView(new ArrayBuffer(12))
  frame.setFloat32(0,-2.5,true)
  gyro.receive({device:pad,reportId:6,data:frame})
  assert.equal(groups['#axes output'][0].textContent,undefined)
  gyro.receive({device:gyro,reportId:6,data:frame})
  assert.equal(groups['#axes output'][0].textContent,'-2.50')
  byId.close.onclick()
  assert.equal(byId.weak.disabled,true)
  assert.equal(groups['#axes output'][0].textContent,'—')
  assert.deepEqual(groups.progress.map(x=>x.value),[0,0])
})
