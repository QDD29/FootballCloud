package cloud.football.domain;
public class DomainException extends RuntimeException {
 private static final long serialVersionUID=1L; public final String code;
 public DomainException(String code,String message){super(message);this.code=code;}
}
