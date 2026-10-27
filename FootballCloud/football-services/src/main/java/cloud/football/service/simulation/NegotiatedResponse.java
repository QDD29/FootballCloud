package cloud.football.service.simulation;

/** Internal EJB capability, never accepted in an HTTP request or model tool argument. */
public final class NegotiatedResponse {
 public final String decision;
 public NegotiatedResponse(String decision){
  if(!java.util.Arrays.asList("ACCEPTED","COUNTERED","REJECTED","SETTLE").contains(decision))throw new IllegalArgumentException("decision");
  this.decision=decision;
 }
}
