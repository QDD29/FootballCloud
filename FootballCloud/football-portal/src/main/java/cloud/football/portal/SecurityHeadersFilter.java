package cloud.football.portal;
import javax.servlet.*;import javax.servlet.annotation.WebFilter;import javax.servlet.http.HttpServletResponse;import java.io.IOException;
@WebFilter("/*") public class SecurityHeadersFilter implements Filter {
 public void init(FilterConfig config){} public void destroy(){}
 public void doFilter(ServletRequest request,ServletResponse response,FilterChain chain)throws IOException,ServletException{
  HttpServletResponse out=(HttpServletResponse)response;
  out.setHeader("X-Content-Type-Options","nosniff");out.setHeader("X-Frame-Options","DENY");out.setHeader("Referrer-Policy","same-origin");
  out.setHeader("Content-Security-Policy","default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'; object-src 'none'");
  chain.doFilter(request,response);
 }
}
