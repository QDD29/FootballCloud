package cloud.football.domain.identity;
import cloud.football.domain.DomainException;import java.security.*;import java.util.*;import javax.crypto.*;import javax.crypto.spec.PBEKeySpec;
public final class Passwords {
 private static final SecureRandom RANDOM=new SecureRandom();private static final int ITERATIONS=210000;
 private Passwords(){}
 public static String token(){byte[] b=new byte[32];RANDOM.nextBytes(b);return Base64.getUrlEncoder().withoutPadding().encodeToString(b);}
 public static String digest(String value){try{byte[] d=MessageDigest.getInstance("SHA-256").digest(value.getBytes("UTF-8"));StringBuilder s=new StringBuilder();for(byte b:d)s.append(String.format("%02x",b&255));return s.toString();}catch(Exception e){throw new IllegalStateException(e);}}
 public static String hash(String password){if(password==null||password.length()<12||password.length()>128)throw new DomainException("INVALID_INPUT","密码长度须为12至128个字符");byte[] salt=new byte[16];RANDOM.nextBytes(salt);return "pbkdf2-sha256$"+ITERATIONS+"$"+Base64.getEncoder().encodeToString(salt)+"$"+Base64.getEncoder().encodeToString(derive(password,salt,ITERATIONS));}
 public static boolean verify(String password,String encoded){if(password==null||password.length()>128)return false;try{String[] p=encoded.split("\\$");if(p.length!=4||!p[0].equals("pbkdf2-sha256"))return false;int rounds=Integer.parseInt(p[1]);if(rounds<100000||rounds>1000000)return false;return MessageDigest.isEqual(Base64.getDecoder().decode(p[3]),derive(password,Base64.getDecoder().decode(p[2]),rounds));}catch(IllegalArgumentException e){return false;}}
 private static byte[] derive(String password,byte[] salt,int rounds){PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,rounds,256);try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}catch(GeneralSecurityException e){throw new IllegalStateException(e);}finally{spec.clearPassword();}}
}
