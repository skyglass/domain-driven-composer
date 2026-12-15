@domain
Feature: Neutral Protocol Admission
  Lets in a WebSocket session's handshake, protocol version, and first message, or refuses them with a mitigation.

  Background:
    Given the gateway serves the protocol version 1
    And the installation allows the browser origin "https://console.rewind-bank.example"

  @id:scn~domain-neutral-protocol-admission_admits-a-handshake-without-an-origin~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: A Handshake Without an Origin Is Admitted
    When a handshake without an origin is admitted
    Then the gateway lets it in

  @id:scn~domain-neutral-protocol-admission_admits-an-allowed-origin~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: A Handshake From an Allowed Origin Is Admitted
    When a handshake from "https://console.rewind-bank.example" is admitted
    Then the gateway lets it in

  @id:scn~domain-neutral-protocol-admission_refuses-another-origin~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: A Handshake From Another Origin Is Refused
    When a handshake from "https://evil.example" is admitted
    Then it is refused with the error code "E-SGC-50", whose mitigation names "sgc.gateway.ws.allowed-origins"

  @id:scn~domain-neutral-protocol-admission_admits-a-served-version~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: A Served Protocol Version Is Admitted
    When a login with the protocol version 1 is admitted
    Then the gateway lets it in

  @id:scn~domain-neutral-protocol-admission_refuses-an-unknown-version~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: An Unknown Protocol Version Is Refused
    When a login with the protocol version 7 is admitted
    Then it is refused with the error code "E-SGC-51", whose mitigation names the versions "1"

  @id:scn~domain-neutral-protocol-admission_refuses-a-command-before-the-login~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: A Command Before the Login Is Refused
    When the first message "execute" of a session is admitted
    Then it is refused with the error code "E-SGC-52", whose mitigation names "login"

  @id:scn~domain-neutral-protocol-admission_admits-the-login-first~1
  # Covers: dom~neutral-protocol-admission~1
  # Needs: at
  Scenario: The Login as the First Message Is Admitted
    When the first message "login" of a session is admitted
    Then the gateway lets it in
