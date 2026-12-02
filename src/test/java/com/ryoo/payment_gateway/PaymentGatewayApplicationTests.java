package com.ryoo.payment_gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.repository.support.Repositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
@Tag("integration")
class PaymentGatewayApplicationTests {
  @TestConfiguration(proxyBeanMethods = false)
  static class Infrastructure {
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
      return new PostgreSQLContainer("postgres:18.7");
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
      return new GenericContainer<>("redis:7.4.9").withExposedPorts(6379);
    }
  }

  @Autowired JdbcTemplate jdbc;
  @Autowired EntityManager entityManager;
  @Autowired StringRedisTemplate redis;

  @Test
  @Transactional
  void contextLoads() {
    jdbc.update("insert into harness_probe (id, label) values (?, ?)", 1L, "ready");
    var probe = QHarnessProbe.harnessProbe;
    assertThat(
            new JPAQueryFactory(entityManager)
                .select(probe.label)
                .from(probe)
                .where(probe.id.eq(1L))
                .fetchOne())
        .isEqualTo("ready");
  }

  @Test
  void everyApplicationTableHasAnEntity() {
    var tables =
        jdbc.queryForList(
            """
        select tablename from pg_tables
        where schemaname=current_schema() and tablename <> 'flyway_schema_history'
        """,
            String.class);
    var mapped =
        entityManager.getMetamodel().getEntities().stream()
            .map(
                entity ->
                    entity.getJavaType().getAnnotation(jakarta.persistence.Table.class).name())
            .toList();
    assertThat(mapped).containsExactlyInAnyOrderElementsOf(tables);
  }

  @Test
  void allDomainEntitiesHaveComposedRepositories(@Autowired ApplicationContext context)
      throws ClassNotFoundException {
    var repositories = new Repositories(context);
    for (var entity : entityManager.getMetamodel().getEntities()) {
      var type = entity.getJavaType();
      if (type == HarnessProbe.class) continue;
      var metadata = repositories.getRequiredRepositoryInformation(type);
      var repository = metadata.getRepositoryInterface();
      assertThat(repository.getSimpleName()).isEqualTo(type.getSimpleName() + "Repository");
      assertThat(JpaRepository.class.isAssignableFrom(repository)).isTrue();
      var fragment = Class.forName(repository.getName() + "Custom");
      assertThat(fragment.isAssignableFrom(repository)).isTrue();
      assertThat(fragment.isAssignableFrom(Class.forName(fragment.getName() + "Impl"))).isTrue();
    }
  }

  @Test
  void applicationSchemaContainsNoCustomRoutines() {
    var routines =
        jdbc.queryForList(
            """
        select routine_name from information_schema.routines
        where routine_schema=current_schema()
        """,
            String.class);
    assertThat(routines).isEmpty();
  }

  @Test
  void storesAndReadsRedisValue() {
    String key = "harness:" + UUID.randomUUID();
    try {
      redis.opsForValue().set(key, "ready");
      assertThat(redis.opsForValue().get(key)).isEqualTo("ready");
    } finally {
      redis.delete(key);
    }
  }
}
