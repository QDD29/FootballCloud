package cloud.football.portal;

/** The domain environment used by the SaaS entry points. */
interface ICloud {
    FootballServiceConnection connection();
    ServicePortalDirector portal();
}
