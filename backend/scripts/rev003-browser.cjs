const {chromium}=require('../target/rev-browser/node_modules/playwright-core'),assert=require('node:assert/strict')
assert.equal(process.env.PGHOST,'127.0.0.1')
assert.equal(process.env.PGUSER,'engtest')
assert.match(process.env.BASE,/^http:\x2f\x2f127\.0\.0\.1:\d+$/)
const sql=q=>require('node:child_process').execFileSync('psql',['-XqAt','-v','ON_ERROR_STOP=1','-d','auth_test_browser','-c',q],{encoding:'utf8'}).trim()
async function run(browser,width){
 const p=await browser.newPage({viewport:{width,height:width>600?920:844},isMobile:width<600,hasTouch:width<600})
 const errors=[]
 p.on('pageerror',e=>errors.push(e.name))
 p.on('response',r=>{if(r.url().includes('/auth/'))console.log(r.url().split('/').pop(),r.status())})
 p.setDefaultTimeout(16000)
 let posts=0,gets=0,bad=0,alerts=0
 await p.route('**/api/v1/demo/batches/**', route=>{
   if(route.request().method()==='GET'){gets++;if(bad>0){bad--;return route.fulfill({status:503,body:'unavailable'})}}
   return route.continue()
 })
 p.on('request',r=>{if(r.url().includes('/demo/sources/'))posts++; if(r.url().endsWith('/demo/alerts'))alerts++})
 const click=(name,role='button')=>p.getByRole(role,{name,exact:true}).click()
 const visible=t=>p.getByText(t).filter({visible:true}).first().waitFor()
 const login=async username=>{
   await p.getByPlaceholder('输入用户名').fill(username)
   await p.locator('#password').fill(process.env.REV_PASS)
   await click('登录')
   await visible('你好，'+username).catch(async e=>{console.log(p.url(),await p.getByRole('heading').allTextContents(),await p.getByRole('alert').allTextContents());throw e})
 }
 const submit=async type=>{
   await click(type+' 文本','tab')
   await click('填入合成样本')
   const response=p.waitForResponse(r=>r.url().includes('/demo/sources/'))
   await click('导入 '+type+' 日志')
   const data=await (await response).json()
   assert.equal(data.detectionStatus,'PENDING')
   await visible('排队中')
   return data.batchId
 }
 await p.goto(process.env.BASE)
 await login('tester')
 await click('导入日志')
 bad=3
 const id=await submit('SSH')
 await visible('读取状态失败')
 assert.equal(gets,3);assert.equal(posts,1)
 const prior=alerts
 await click('重新读取状态')
 await visible('检测完成')
 assert.equal(posts,1)
 assert.ok(alerts>prior)
 console.log(width,'login SSH retry GET and refresh PASS')
 sql("UPDATE fixture_control SET broken=true")
 await submit('Nginx')
 await visible('检测失败')
 sql("UPDATE fixture_control SET broken=false")
 await click('重试检测')
 await visible('检测完成')
 assert.equal(posts,2)
 assert.equal(sql("SELECT count(*) FROM detection_retry_audit"),width>600?'1':'2')
 console.log(width,'nginx failed and ADMIN retry PASS')
 await submit('SSH')
 await click('关闭导入')
 await click('日志查询','link')
 await p.waitForURL('**/logs')
 const before=gets
 await p.waitForTimeout(2600)
 assert.equal(gets,before)
 await click('退出登录')
 await login('analyst')
 await click('导入日志')
 await click('批次查询','tab')
 await p.getByPlaceholder('输入接收回执中的 UUID').fill(id)
 await click('查询检测进度')
 await visible('未找到该资源')
 assert.equal(await p.getByText('已接收').filter({visible:true}).count(),0)
 console.log(width,'unmount logout account isolation PASS')
 assert.deepEqual(errors,[])
 await p.close()
}
;(async()=>{
 const browser=await chromium.launch({executablePath:'/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',headless:true})
 try {for (const w of [1440,390])await run(browser,w)}finally{await browser.close()}
})().catch(e=>{console.error(e.name,e.stack?.split('\n').filter(line=>line.includes('rev003-browser.cjs:')));process.exitCode=1})
