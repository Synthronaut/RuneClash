const {chromium}=require('../../BTD-Website/node_modules/playwright'),fs=require("fs"),path=require("path"),assert=require("assert");
(async()=>{
const browser=await chromium.launch({channel:'chrome',headless:true});
try{
for(const [width,height] of [[1440,930],[375,810],[820,970],[320,710]]){
const page=await browser.newPage({viewport:{width,height}});
const errors=[];
page.on("pageerror",e=>errors.push(e.message));page.on("response",r=>{if(r.status()>=400)errors.push(r.url())});
if(!process.argv[2])await page.route('https://test.local/**',route=>{
const name=new URL(route.request().url()).pathname.slice(1)||'index.html';
const f=path.join(__dirname,'../website',name);return fs.existsSync(f)?route.fulfill({path:f}):route.abort();
});
await page.goto(process.argv[2]||'https://test.local/',{waitUntil:'networkidle'});
if(width>320)await page.screenshot({path:'rsprox/stage/site'+width+'.png'});
assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
assert(await page.locator('#pins button').count()===5);
await page.getByText('Underworld',{exact:true}).click();await page.getByText('Monkey court',{exact:true}).click();assert((await page.locator('#desc').textContent()).includes('Ba-Ba'));
for(const tab of await page.locator('#groups button').all()){await tab.click();assert(await page.locator('#classes article').count()===4);await page.evaluate(()=>Promise.all([...document.images].map(i=>i.decode())))}
assert(await page.locator('#groups button').count()===6);
await page.locator('nav .outline').click();assert(page.url().endsWith('#download'));
assert.deepEqual(errors,[]);console.log(width,'OK');await page.close();
}
}finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1})
