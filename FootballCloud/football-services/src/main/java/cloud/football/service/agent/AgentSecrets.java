package cloud.football.service.agent;

import cloud.football.domain.DomainException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/** A server-local wrapping key; database backups do not contain plaintext provider keys. */
public final class AgentSecrets {
 private AgentSecrets(){}
 private static Path file(){
  String explicit=System.getProperty("football.agent.keyFile");
  if(explicit!=null&&!explicit.trim().isEmpty())return Paths.get(explicit).toAbsolutePath();
  String data=System.getProperty("jboss.server.data.dir");
  if(data==null)throw new DomainException("AGENT_CONFIG_REQUIRED","服务器尚未配置 Agent 密钥存储目录");
  return Paths.get(data,"football-agent","master.key");
 }
 private static synchronized byte[] key(boolean create)throws Exception{
  Path path=file();
  if(!Files.exists(path)&&create){
   Files.createDirectories(path.getParent());byte[] key=new byte[16];new SecureRandom().nextBytes(key);
   try{Files.write(path,key,StandardOpenOption.CREATE_NEW);path.toFile().setReadable(false,false);path.toFile().setWritable(false,false);path.toFile().setReadable(true,true);path.toFile().setWritable(true,true);}catch(FileAlreadyExistsException ignored){}
  }
  byte[] bytes=Files.readAllBytes(path);if(bytes.length!=16)throw new IllegalStateException("invalid wrapping key");return bytes;
 }
 public static String encrypt(String plain,String scope){
  try{return seal(plain,scope,key(true));}catch(Exception e){throw new DomainException("AGENT_CONFIG_REQUIRED","无法保存模型凭据，请检查服务器密钥目录");}
 }
 public static String decrypt(String value,String scope){
  try{return open(value,scope,key(false));}catch(Exception e){throw new DomainException("AGENT_CONFIG_REQUIRED","模型凭据无法解密，请恢复服务器密钥或重新填写 API Key");}
 }
 static String seal(String plain,String scope,byte[] key)throws Exception{
  byte[] nonce=new byte[12];new SecureRandom().nextBytes(nonce);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));cipher.updateAAD(scope.getBytes(StandardCharsets.UTF_8));
  return Base64.getEncoder().encodeToString(nonce)+"."+Base64.getEncoder().encodeToString(cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
 }
 static String open(String value,String scope,byte[] key)throws Exception{
  String[] parts=value.split("\\.");if(parts.length!=2)throw new IllegalArgumentException();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Base64.getDecoder().decode(parts[0])));cipher.updateAAD(scope.getBytes(StandardCharsets.UTF_8));
  return new String(cipher.doFinal(Base64.getDecoder().decode(parts[1])),StandardCharsets.UTF_8);
 }
}
