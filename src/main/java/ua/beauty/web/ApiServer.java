package ua.beauty.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.eclipse.jetty.ee10.servlet.FilterHolder;
import org.eclipse.jetty.ee10.servlet.ServletContextHandler;
import org.eclipse.jetty.ee10.servlet.ServletHolder;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import ua.beauty.io.JsonMapperFactory;
import ua.beauty.repository.ClientRepository;
import ua.beauty.repository.ServiceRepository;

import java.util.EnumSet;
import java.util.Objects;

/**
 * Embedded Jetty 12 HTTP server wiring shared {@link JsonSupport}, servlet filters
 * ({@link RequestLoggingFilter} outermost, {@link ErrorHandlingFilter} inner),
 * and domain servlets ({@link ServiceServlet}, {@link ClientServlet}, {@link NotFoundServlet}).
 */
public class ApiServer {

    private final Server server;
    private final ServerConnector connector;
    private final ValidatorFactory validatorFactory;

    /**
     * Creates an embedded Jetty server on {@code port} ({@code 0} selects an ephemeral free port).
     *
     * @param port     TCP port to bind ({@code 0} for random free port)
     * @param services beauty services repository
     * @param clients  beauty clients repository
     */
    public ApiServer(int port, ServiceRepository services, ClientRepository clients) {
        Objects.requireNonNull(services, "ServiceRepository must not be null");
        Objects.requireNonNull(clients, "ClientRepository must not be null");

        this.server = new Server();
        this.connector = new ServerConnector(server);
        this.connector.setPort(port);
        this.server.addConnector(connector);

        ObjectMapper mapper = JsonMapperFactory.createJsonMapper();
        this.validatorFactory = Validation.buildDefaultValidatorFactory();
        JsonSupport jsonSupport = new JsonSupport(mapper, validatorFactory.getValidator());

        ServletContextHandler context = new ServletContextHandler(ServletContextHandler.NO_SESSIONS);
        context.setContextPath("/");

        EnumSet<DispatcherType> allDispatches = EnumSet.of(DispatcherType.REQUEST);
        // Logging filter registered FIRST (outermost) so it sees final status set by ErrorHandlingFilter
        context.addFilter(new FilterHolder(new RequestLoggingFilter()), "/*", allDispatches);
        context.addFilter(new FilterHolder(new ErrorHandlingFilter(jsonSupport)), "/*", allDispatches);

        context.addServlet(new ServletHolder(new ServiceServlet(services, jsonSupport)), "/api/services/*");
        context.addServlet(new ServletHolder(new ClientServlet(clients, jsonSupport)), "/api/clients/*");
        context.addServlet(new ServletHolder(new NotFoundServlet()), "/");

        this.server.setHandler(context);
    }

    /**
     * Starts the embedded Jetty server.
     *
     * @throws Exception if Jetty fails to start
     */
    public void start() throws Exception {
        server.start();
    }

    /**
     * Stops the embedded Jetty server and closes the Jakarta {@link ValidatorFactory}.
     *
     * @throws Exception if Jetty fails to stop cleanly
     */
    public void stop() throws Exception {
        try {
            if (server.isRunning() || server.isStarting()) {
                server.stop();
            }
        } finally {
            validatorFactory.close();
        }
    }

    /**
     * Blocks the calling thread until the Jetty server stops.
     *
     * @throws InterruptedException if interrupted while waiting
     */
    public void join() throws InterruptedException {
        server.join();
    }

    /**
     * Returns the actual TCP port the server is bound to (useful when configured with port {@code 0}).
     *
     * @return bound port number
     */
    public int port() {
        return connector.getLocalPort();
    }
}
