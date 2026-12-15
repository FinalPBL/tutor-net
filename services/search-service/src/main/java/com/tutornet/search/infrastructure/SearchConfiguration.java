package com.tutornet.search.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.out.http.HttpProjectionSnapshots;
import com.tutornet.search.adapter.out.persistence.JdbcRebuildStore;
import com.tutornet.search.adapter.out.search.ElasticsearchIndex;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.port.in.*;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.application.usecase.*;
import com.tutornet.search.domain.*;
import com.tutornet.search.platform.id.IdGenerator;
import java.time.Clock;
import java.util.*;
import javax.sql.DataSource;
import org.flywaydb.core.api.Location;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SearchProperties.class)
@ConditionalOnProperty(prefix = "search", name = "enabled", havingValue = "true")
public class SearchConfiguration {
    @Bean
    org.springframework.boot.health.contributor.HealthIndicator searchElasticsearchHealthIndicator(
            ElasticsearchIndex index) {
        return () -> index.healthy()
                ? org.springframework.boot.health.contributor.Health.up().build()
                : org.springframework.boot.health.contributor.Health.down().build();
    }

    @Bean
    @Order(1)
    FlywayConfigurationCustomizer searchMigrations() {
        return config -> {
            var locations = new ArrayList<>(Arrays.stream(config.getLocations())
                    .map(Location::getDescriptor)
                    .toList());
            locations.add("classpath:db/migration/search");
            config.locations(locations.toArray(String[]::new));
        };
    }

    @Bean
    ProjectionCodec projectionCodec(ObjectMapper json) {
        return new ProjectionCodec(json);
    }

    @Bean
    ElasticsearchIndex searchIndex(
            RestClient platformRestClient,
            ObjectMapper json,
            SearchProperties p,
            Clock clock,
            IdGenerator ids,
            @Value("${search.snapshot-cursor-key:}") String snapshotCursorKey) {
        return new ElasticsearchIndex(
                platformRestClient,
                json,
                p.elasticsearchUrl(),
                p.elasticsearchApiKey(),
                clock,
                ids::nextId,
                snapshotCursorKey);
    }

    @Bean
    RebuildStore rebuildStore(DataSource dataSource, PlatformTransactionManager tx, Clock clock) {
        return new JdbcRebuildStore(dataSource, new TransactionTemplate(tx), clock);
    }

    @Bean
    ProjectionSnapshots projectionSnapshots(
            RestClient platformRestClient, ObjectMapper json, ProjectionCodec codec, SearchProperties p) {
        var sources = new EnumMap<ProjectionSource, HttpProjectionSnapshots.Endpoint>(ProjectionSource.class);
        p.sources()
                .forEach((key, value) -> sources.put(
                        ProjectionSource.valueOf(key.toUpperCase(Locale.ROOT)),
                        new HttpProjectionSnapshots.Endpoint(value.baseUrl(), value.token())));
        var profile = p.profileUrl().isBlank()
                ? null
                : new HttpProjectionSnapshots.Endpoint(p.profileUrl(), p.profileToken());
        if (p.legacyProfileEnabled() && (profile == null || p.profileToken().isBlank()))
            throw new IllegalArgumentException(
                    "Legacy Profile mode requires profile-url and externally supplied profile-token");
        var skill = p.skillUrl().isBlank() ? null : new HttpProjectionSnapshots.Endpoint(p.skillUrl(), p.skillToken());
        if (p.legacySkillEnabled() && (skill == null || p.skillToken().isBlank()))
            throw new IllegalArgumentException(
                    "Legacy Skill mode requires skill-url and externally supplied skill-token");
        return new HttpProjectionSnapshots(platformRestClient, json, codec, sources, profile, skill);
    }

    @Bean
    SearchOperations searchOperations(SearchIndex index) {
        return new SearchUseCase(index);
    }

    @Bean
    ProjectionOperations projectionOperations(
            SearchIndex index, RebuildStore jobs, ProjectionSnapshots snapshots, SearchProperties p) {
        return new ProjectionUseCase(index, jobs, snapshots, p.ownerSources());
    }

    @Bean
    RebuildOperations rebuildOperations(
            RebuildStore jobs, SearchIndex index, ProjectionSnapshots snapshots, IdGenerator ids, SearchProperties p) {
        return new RebuildUseCase(jobs, index, snapshots, ids::nextId, p.ownerSources());
    }

    @Bean
    ApplicationRunner initializeSearch(SearchIndex index, RebuildStore jobs) {
        return args -> jobs.locked(
                IndexType.TUTORS,
                () -> jobs.locked(IndexType.OPPORTUNITIES, () -> {
                    for (var type : IndexType.values()) index.initialize(type);
                    return null;
                }));
    }
}
