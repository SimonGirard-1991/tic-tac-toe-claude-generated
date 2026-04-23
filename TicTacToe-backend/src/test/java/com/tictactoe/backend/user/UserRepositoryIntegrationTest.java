package com.tictactoe.backend.user;

import com.tictactoe.backend.testsupport.SqliteTestDatabase;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for {@link UserRepository} against a real embedded SQLite
 * database with the production Flyway migrations applied. These are the tests
 * that would catch a dialect mismatch, an UNIQUE-constraint misconfiguration,
 * or a broken upsert — a mock-based test would silently pass for all of them.
 */
@TestInstance(Lifecycle.PER_CLASS)
class UserRepositoryIntegrationTest {

    private static SqliteTestDatabase db;
    private UserRepository userRepository;

    @BeforeAll
    void createDatabase() {
        db = SqliteTestDatabase.create();
    }

    @AfterAll
    void tearDown() {
        db.close();
    }

    @BeforeEach
    void resetState() {
        db.truncateAll();
        userRepository = new UserRepository(db.dsl());
    }

    @Test
    void upsertByProviderSubject_inserts_a_new_row_on_first_login() {
        // Act
        User u = userRepository.upsertByProviderSubject(
                "google", "sub-1", "alice@example.com", "Alice", "https://pic/alice");

        // Assert
        assertThat(u.id()).isNotNull();
        assertThat(u.provider()).isEqualTo("google");
        assertThat(u.providerSubject()).isEqualTo("sub-1");
        assertThat(u.email()).isEqualTo("alice@example.com");
        assertThat(u.name()).isEqualTo("Alice");
        assertThat(u.picture()).isEqualTo("https://pic/alice");
    }

    @Test
    void upsertByProviderSubject_preserves_the_existing_id_on_second_login_but_updates_mutable_fields() {
        // Arrange
        User first = userRepository.upsertByProviderSubject(
                "google", "sub-1", "alice@old.com", "Alice Old", "https://pic/old");

        // Act
        // Simulate Google returning updated profile data on a later login.
        User second = userRepository.upsertByProviderSubject(
                "google", "sub-1", "alice@new.com", "Alice New", "https://pic/new");

        // Assert
        assertThat(second.id()).isEqualTo(first.id()); // stable internal id
        assertThat(second.email()).isEqualTo("alice@new.com");
        assertThat(second.name()).isEqualTo("Alice New");
        assertThat(second.picture()).isEqualTo("https://pic/new");

        // And there is exactly one row for (provider, subject).
        assertThat(userRepository.findByProviderSubject("google", "sub-1"))
                .hasValue(second);
    }

    @Test
    void upsertByProviderSubject_treats_different_providers_with_the_same_subject_as_different_users() {
        // Documents the deliberate design: account linking is a separate feature.

        // Act
        User google = userRepository.upsertByProviderSubject(
                "google", "sub-shared", "a@example.com", "A via Google", null);
        User github = userRepository.upsertByProviderSubject(
                "github", "sub-shared", "a@example.com", "A via GitHub", null);

        // Assert
        assertThat(google.id()).isNotEqualTo(github.id());
    }

    @Test
    void findByProviderSubject_returns_empty_for_an_unknown_tuple() {
        // Act
        Optional<User> found =
                userRepository.findByProviderSubject("google", "nobody");

        // Assert
        assertThat(found).isEmpty();
    }

    @Test
    void findByProviderSubject_returns_the_row_for_a_known_tuple() {
        // Arrange
        User inserted = userRepository.upsertByProviderSubject(
                "google", "sub-1", "alice@example.com", "Alice", null);

        // Act
        Optional<User> found =
                userRepository.findByProviderSubject("google", "sub-1");

        // Assert
        assertThat(found).hasValue(inserted);
    }

    @Test
    void getById_returns_the_user_when_it_exists() {
        // Arrange
        User inserted = userRepository.upsertByProviderSubject(
                "google", "sub-1", "alice@example.com", "Alice", null);

        // Act + Assert
        assertThat(userRepository.getById(inserted.id())).isEqualTo(inserted);
    }

    @Test
    void getById_throws_UserAccountMissingException_when_the_row_is_gone() {
        // Act + Assert
        assertThatThrownBy(() -> userRepository.getById("no-such-id"))
                .isInstanceOf(UserAccountMissingException.class)
                .extracting("userId")
                .isEqualTo("no-such-id");
    }
}
