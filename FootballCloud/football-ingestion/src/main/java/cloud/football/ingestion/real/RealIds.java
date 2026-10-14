package cloud.football.ingestion.real;

public final class RealIds {
    public static final String COMPETITION="REAL:PL:COMP:PL";
    public static final String SEASON="REAL:PL:SEASON:2025-26";
    public static final String STAGE="REAL:PL:STAGE:LEAGUE";
    private RealIds() { }
    public static String team(String sourceId){return "REAL:PL:TEAM:"+sourceId;}
    public static String player(String sourceId){return "REAL:PL:PLAYER:"+sourceId;}
    public static String match(String sourceId){return "REAL:PL:MATCH:"+sourceId;}
    public static String row(String publication,String publicId){return publication+"|"+publicId;}
}
