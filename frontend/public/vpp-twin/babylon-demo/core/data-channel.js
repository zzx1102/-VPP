export class DataChannel {
  constructor({url,onData,onStatus}={}){ this.url=url; this.onData=onData||(()=>{}); this.onStatus=onStatus||(()=>{}); this.socket=null; this.timer=null; this.connected=false; }
  connect(){ if(!this.url){ this.onStatus('模拟数据'); this.timer=setInterval(()=>this.onData(this.sample()),1600); return; } try{ this.socket=new WebSocket(this.url); this.socket.onopen=()=>{this.connected=true;this.onStatus('WebSocket 已连接');}; this.socket.onmessage=e=>{try{this.onData(JSON.parse(e.data));}catch(err){}}; this.socket.onerror=()=>this.onStatus('WebSocket 不可用，使用模拟数据'); this.socket.onclose=()=>{this.connected=false;this.onStatus('模拟数据');}; }catch(err){ this.onStatus('模拟数据'); } }
  sample(){ const t=Date.now()/1000; return {greenhouse:{temperature:24+Math.sin(t/5)*1.6,humidity:68+Math.sin(t/7)*4,co2:650+Math.sin(t/4)*45,soil:54+Math.sin(t/8)*5},power:{pv:118+Math.sin(t/3)*22,load:76+Math.sin(t/6)*10,soc:62+Math.sin(t/10)*18},fault:false}; }
  send(payload){ if(this.socket&&this.connected)this.socket.send(JSON.stringify(payload)); }
  dispose(){ if(this.timer)clearInterval(this.timer); if(this.socket)this.socket.close(); }
}
