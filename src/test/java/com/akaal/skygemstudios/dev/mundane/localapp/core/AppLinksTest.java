package com.akaal.skygemstudios.dev.mundane.localapp.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AppLinksTest {

    @Test
    void nginxProxyPassWithItsLocation() {
        String conf = """
                server {
                  listen 80;
                  location / { try_files $uri /index.html; }
                  location /api/ {
                    proxy_pass http://host.docker.internal:9197;
                  }
                  location /auth { proxy_pass http://auth-service; }
                }
                """;
        assertThat(AppLinks.nginxTargets(conf)).containsExactly(
                new AppLinks.Target("host.docker.internal", 9197, "nginx proxy /api/"),
                new AppLinks.Target("auth-service", 80, "nginx proxy /auth"));
    }

    @Test
    void viteProxyShortAndLongForms() {
        String config = """
                export default defineConfig({
                  server: {
                    port: 5180,
                    proxy: {
                      '/api': { target: 'http://127.0.0.1:7070', changeOrigin: true },
                      '/ws': 'http://localhost:9000',
                    },
                  },
                })
                """;
        assertThat(AppLinks.viteTargets(config)).containsExactly(
                new AppLinks.Target("127.0.0.1", 7070, "Vite proxy /api"),
                new AppLinks.Target("localhost", 9000, "Vite proxy /ws"));
    }

    @Test
    void urlsInEnvironmentAndConfig() {
        assertThat(AppLinks.envTargets("PATH=/usr/bin\nSPRING_DATASOURCE_URL=jdbc:postgresql://db:5432/app\n"))
                .containsExactly(new AppLinks.Target("db", 5432, "SPRING_DATASOURCE_URL"));
        assertThat(AppLinks.configTargets("spring:\n  data:\n    mongodb:\n      uri: mongodb://localhost:27017/shop\n# url: http://old:1\n", "application.yml"))
                .containsExactly(new AppLinks.Target("localhost", 27017, "application.yml uri"));
    }

    @Test
    void hostsAreResolvedFromTheCallersPointOfView() {
        var backend = new AppLinks.Endpoint("pid-1", false, 1, "/b", null, null, null, "java", true, Set.of(9197));
        var frontend = new AppLinks.Endpoint("container-web", true, null, null, "web", "shop", "web", "nginx", true, Set.of(9198));
        var db = new AppLinks.Endpoint("container-shop-db-1", true, null, null, "shop-db-1", "shop", "db", "postgres", false, Set.of(5432));
        var resolver = new AppLinks.Resolver(List.of(backend, frontend, db));

        assertThat(resolver.resolve(frontend, "host.docker.internal", 9197)).contains("pid-1");
        assertThat(resolver.resolve(frontend, "localhost", 9197)).isEmpty(); // the container itself
        assertThat(resolver.resolve(frontend, "db", 5432)).contains("container-shop-db-1"); // compose service name
        assertThat(resolver.resolve(backend, "localhost", 5432)).contains("container-shop-db-1"); // published port
        assertThat(resolver.resolve(backend, "example.com", 443)).isEmpty();
    }
}
