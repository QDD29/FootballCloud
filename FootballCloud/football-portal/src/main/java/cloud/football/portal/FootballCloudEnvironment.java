package cloud.football.portal;

final class FootballCloudEnvironment implements ICloud {
    private final FootballServiceConnection connection = new FootballServiceConnection();
    private final ServicePortalDirector portal = new ServicePortalDirector(new ServicePortalBuilder());

    @Override
    public FootballServiceConnection connection() {
        return connection;
    }

    @Override
    public ServicePortalDirector portal() {
        return portal;
    }
}
