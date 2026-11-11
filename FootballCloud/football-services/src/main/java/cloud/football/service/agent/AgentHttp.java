package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import cloud.football.service.support.Json;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One bounded attempt. No automatic transport retry and no remote body/header logging. */
public class AgentHttp {
 private final int connectMs,readMs,totalMs;
 public AgentHttp(){this(15000,60000,65000);}
 AgentHttp(int connectMs,int readMs,int totalMs){this.connectMs=connectMs;this.readMs=readMs;this.totalMs=totalMs;}
 protected long nanoTime(){return System.nanoTime();}
 protected ScheduledFuture<?> schedule(Runnable work,int delay)throws javax.naming.NamingException{return ((ScheduledExecutorService)new javax.naming.InitialContext().lookup("java:comp/DefaultManagedScheduledExecutorService")).schedule(work,delay,TimeUnit.MILLISECONDS);}
 protected HttpURLConnection open(String url)throws IOException{AgentProviders.validateUrl(url,true);return (HttpURLConnection)new URL(url).openConnection();}
 private int remaining(long start,AtomicBoolean expired)throws SocketTimeoutException{long left=totalMs-TimeUnit.NANOSECONDS.toMillis(nanoTime()-start);if(expired.get()||left<=0)throw new SocketTimeoutException();return (int)Math.max(1,left);}
 public JsonNode get(String url,Map<String,String> headers){return request("GET",url,headers,null);}
 public JsonNode post(String url,Map<String,String> headers,JsonNode body){return request("POST",url,headers,body);}
 protected HttpURLConnection openGet(String url)throws IOException{AgentProviders.validateUrl(url.split("\\?",2)[0],true);return (HttpURLConnection)new URL(url).openConnection();}
 private JsonNode request(String method,String url,Map<String,String> headers,JsonNode body){
  HttpURLConnection connection=null;ScheduledFuture<?> deadline=null;AtomicBoolean expired=new AtomicBoolean();long start=nanoTime();
  try{
   connection="GET".equals(method)?openGet(url):open(url);final HttpURLConnection active=connection;deadline=schedule(()->{expired.set(true);active.disconnect();},remaining(start,expired));
   connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(Math.min(connectMs,remaining(start,expired)));connection.setReadTimeout(Math.min(readMs,remaining(start,expired)));connection.setRequestMethod(method);if(body!=null)connection.setDoOutput(true);
   connection.setRequestProperty("Content-Type","application/json");connection.setRequestProperty("Accept","application/json");
   for(Map.Entry<String,String> h:headers.entrySet())connection.setRequestProperty(h.getKey(),h.getValue());
   if(body!=null){byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);connection.setFixedLengthStreamingMode(bytes.length);
   try(OutputStream stream=connection.getOutputStream()){stream.write(bytes);}}remaining(start,expired);int status=connection.getResponseCode();remaining(start,expired);
   if(status<200||status>=300)throw remote(status,url,connection.getHeaderField("Retry-After"));
   byte[] response;
   try(InputStream in=connection.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){
    byte[] chunk=new byte[8192];while(true){connection.setReadTimeout(Math.min(readMs,remaining(start,expired)));int count=in.read(chunk);if(count==-1)break;if(buffer.size()+count>2*1024*1024)throw AgentProviderFailure.invalid("模型响应超过大小限制，本轮未执行");buffer.write(chunk,0,count);}remaining(start,expired);response=buffer.toByteArray();
   }
   try(com.fasterxml.jackson.core.JsonParser parser=Json.MAPPER.getFactory().createParser(response)){
    JsonNode value=Json.MAPPER.readTree(parser);if(value==null||!value.isObject()||parser.nextToken()!=null)throw new IOException();remaining(start,expired);return value;
   }catch(SocketTimeoutException timeout){throw timeout;}catch(Exception invalid){throw AgentProviderFailure.invalid("供应商响应为空、不完整或不是有效JSON对象，本轮未执行");}
  }catch(DomainException failure){throw failure;}catch(SocketTimeoutException timeout){throw AgentProviderFailure.timeout();}
  catch(Exception unavailable){if(expired.get())throw AgentProviderFailure.timeout();throw new AgentProviderFailure("AGENT_PROVIDER_UNAVAILABLE","模型连接或响应中断，本轮已停止；请检查供应商状态后手动继续",0,0);}
  finally{if(deadline!=null)deadline.cancel(false);if(connection!=null)connection.disconnect();}
 }
 static DomainException remote(int status){return remote(status,"",null);}
 static DomainException remote(int status,String url){return remote(status,url,null);}
 static DomainException remote(int status,String url,String retryHeader){
  if(status==402)return new AgentProviderFailure("AGENT_PROVIDER_BALANCE","供应商账户余额不足，本轮已停止；充值或更换模型后可继续（HTTP 402）",status,0);
  if(status==429)return new AgentProviderFailure("AGENT_PROVIDER_RATE_LIMITED","供应商限流，本轮已停止；请等待重试时间后手动继续（HTTP 429）",status,AgentProviderFailure.retryAt(retryHeader,System.currentTimeMillis(),30));
  if(url.endsWith("/v1/tools/fetch")&&(status==403||status==404))return new DomainException("AGENT_FETCH_UNAVAILABLE",status==403?"网页读取被供应商安全策略拒绝，请改用其他公开来源（HTTP 403）":"该网页无法提取正文；请换用其他原始来源，不要反复请求同一地址（HTTP 404）");
  if(status==408||status==504)return new AgentProviderFailure(url.contains("/v1/tools/")?"AGENT_WEB_TIMEOUT":"AGENT_PROVIDER_TIMEOUT","供应商请求超时，本轮已停止；可稍后手动继续（HTTP "+status+"）",status,0);
  if(status>=500||status>=300&&status<400)return new AgentProviderFailure("AGENT_PROVIDER_UNAVAILABLE","供应商暂不可用，本轮已停止（HTTP "+status+"）",status,retryHeader==null?0:AgentProviderFailure.retryAt(retryHeader,System.currentTimeMillis(),5));
  String hint=status==401||status==403?"API Key 无效或没有该接口权限":status==404?"模型或接口不存在":status==400||status==422?"模型不支持当前工具调用格式，或模型名称/参数无效":"供应商请求失败";
  return new AgentProviderFailure("AGENT_PROVIDER_ERROR",hint+"（HTTP "+status+"）",status,0);
 }
}
