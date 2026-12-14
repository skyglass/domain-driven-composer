package io.github.skyglass.ddc.gateway.access.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.skyglass.ddc.database.spi.PasswordAdmission;
import io.github.skyglass.ddc.gateway.access.RecordingLog;
import io.github.skyglass.ddc.gateway.access.domain.ClientAdmission;
import io.github.skyglass.ddc.identity.spi.ClientAccount;
import io.github.skyglass.ddc.identity.spi.ClientAccounts;
import io.github.skyglass.ddc.identity.spi.IdentityProviderUnavailableException;

class ClientAuthorizerUseCaseTest {
    private final Map<String, ClientAccount> accounts = new HashMap<>();
    private final List<String> log = new ArrayList<>();
    private boolean unavailable;
    private final ClientAccounts lookup = name -> {
        if (this.unavailable) {
            throw new IdentityProviderUnavailableException("E-IDP-10: down", null);
        }
        return Optional.ofNullable(this.accounts.get(name));
    };

    private ClientAuthorizerUseCase authorizer(final ClientAdmission admission) {
        return new ClientAuthorizerUseCase(this.lookup, admission, new RecordingLog(this.log));
    }

    // [utest -> dsn~postgresql-authorizes-keycloak-admits~1]
    @Test
    void refusesAnUnknownAccountAsAWrongPasswordAndLogsWhy() {
        final PasswordAdmission refused = authorizer(ClientAdmission.ROLE).admitPasswordLogin("ben");
        assertThat(refused).isInstanceOfSatisfying(PasswordAdmission.Refused.class, refusal -> assertThat(
                refusal.message()).startsWith("E-DDC-74").contains("password authentication failed for user 'ben'"));
        assertThat(this.log).anyMatch(entry -> entry.contains("unknown"));
    }

    @Test
    void refusesForNowWhenTheIdentityProviderCannotBeAsked() {
        this.unavailable = true;
        assertThat(authorizer(ClientAdmission.ROLE).admitPasswordLogin("ben")).isInstanceOfSatisfying(
                PasswordAdmission.Refused.class, refusal -> assertThat(refusal.message()).startsWith("E-DDC-75"));
    }

    @Test
    void endsOnlyTheSessionsOfAnAccountThatMayNoLongerLogInAndForgetsEndedSessions() throws Exception {
        this.accounts.put("ben", new ClientAccount("ben", true, Set.of(ClientAdmission.CLIENT_ROLE)));
        this.accounts.put("ann", new ClientAccount("ann", true, Set.of(ClientAdmission.CLIENT_ROLE)));
        final ClientAuthorizerUseCase authorizer = authorizer(ClientAdmission.ROLE);
        final var ben = (PasswordAdmission.Admitted) authorizer.admitPasswordLogin("ben");
        final var benAgain = (PasswordAdmission.Admitted) authorizer.admitPasswordLogin("ben");
        final var ann = (PasswordAdmission.Admitted) authorizer.admitPasswordLogin("ann");
        benAgain.sessionEnd().complete("closed by the client");
        this.accounts.put("ben", new ClientAccount("ben", false, Set.of(ClientAdmission.CLIENT_ROLE)));
        assertThat(authorizer.endRefusedPasswordSessions()).isEqualTo(1);
        assertThat(ben.sessionEnd()).isCompletedWithValueMatching(reason -> reason.startsWith("E-DDC-76"));
        assertThat(ann.sessionEnd()).isNotDone();
        assertThat(authorizer.endRefusedPasswordSessions()).isZero();
        this.unavailable = true;
        assertThatThrownBy(authorizer::endRefusedPasswordSessions)
                .isInstanceOf(IdentityProviderUnavailableException.class);
        assertThat(ann.sessionEnd()).isNotDone();
    }

    @Test
    void admitsEveryPasswordLoginAndEndsNothingWithoutAdmission() throws Exception {
        this.unavailable = true;
        final ClientAuthorizerUseCase authorizer = authorizer(ClientAdmission.NONE);
        assertThat(authorizer.admission()).isEqualTo(ClientAdmission.NONE);
        assertThat(authorizer.admitPasswordLogin("ben")).isInstanceOf(PasswordAdmission.Admitted.class);
        assertThat(authorizer.endRefusedPasswordSessions()).isZero();
    }
}
