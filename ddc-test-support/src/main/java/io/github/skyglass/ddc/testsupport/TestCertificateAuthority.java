package io.github.skyglass.ddc.testsupport;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;

import org.bouncycastle.asn1.ASN1UTCTime;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.asn1.x509.Time;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/**
 * The certificate authority of the test environment (ADR-161): created once per machine under a lock and reused by
 * every build and test JVM, it signs the certificate of the shared PostgreSQL container, which names every host a test
 * reaches it by, so that drivers and the gateway verify PostgreSQL with {@code verify-full} as in production. Its files
 * are only for tests: the key of a production database comes from Vault.
 */
public final class TestCertificateAuthority {

    /** The alias of the key and certificate in {@link #serverKeystore()}. */
    public static final String KEYSTORE_ALIAS = "server";

    /** Every name a test reaches the shared PostgreSQL container, the shared Keycloak, or the gateway by. */
    public static final List<String> SERVER_NAMES = List.of("localhost", "host.testcontainers.internal",
            SharedTestDatabase.NETWORK_ALIAS, KeycloakFixture.NETWORK_ALIAS, "ddc-gateway");
    private static final String NAMES_FILE = "server-names";
    private static final String TEMPORARY_DIRECTORY = "java.io.tmpdir";

    private static final Duration VALIDITY = Duration.ofDays(730);
    private static final Duration RENEW_BEFORE = Duration.ofDays(30);
    private static final String SIGNATURE = "SHA256withRSA";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String KEYSTORE_FILE = "server.p12";
    private static final String KEYSTORE_PASSWORD_FILE = "server.p12.password";
    private static final DateTimeFormatter UTC_TIME = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final Path directory;

    private TestCertificateAuthority(final Path directory) {
        this.directory = directory;
    }

    /**
     * Returns the machine's test authority, creating it, or renewing it shortly before it expires.
     *
     * @return the authority
     */
    public static TestCertificateAuthority shared() {
        return Holder.SHARED;
    }

    /**
     * Returns a second authority of the machine, whose server certificate names the same hosts: the certificate a gateway
     * presents as its own instead of the database's (ADR-161, ADR-182). A client trusts both roots.
     *
     * @return the gateways' authority
     */
    public static TestCertificateAuthority gateways() {
        return Holder.GATEWAYS;
    }

    /**
     * Returns a third authority of the machine, for the gateway's instances among themselves: its certificate serves
     * both ends of a connection, so the peers of the instance group authenticate each other with mutual TLS (ADR-196).
     *
     * @return the instances' authority
     */
    public static TestCertificateAuthority instances() {
        return Holder.INSTANCES;
    }

    static TestCertificateAuthority in(final Path directory) {
        return in(directory, false);
    }

    private static TestCertificateAuthority in(final Path directory, final boolean bothEnds) {
        BuildLock.whileHolding(directory.resolveSibling(directory.getFileName() + ".lock"), () -> {
            if (!current(directory)) {
                create(directory, bothEnds);
            }
        });
        return new TestCertificateAuthority(directory);
    }

    /**
     * Creates an authority that nobody trusts, for tests that expect a certificate to be refused.
     *
     * @param directory where its certificate is written
     * @return the PEM file of its certificate
     */
    public static Path untrusted(final Path directory) {
        try {
            Files.createDirectories(directory);
            final KeyPair keys = keyPair();
            final X509Certificate certificate = authorityCertificate(keys, "CN=Untrusted Test CA");
            final Path pem = directory.resolve("untrusted-ca.pem");
            Files.writeString(pem, pem(certificate));
            return pem;
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final GeneralSecurityException | OperatorCreationException exception) {
            throw new IllegalStateException("The untrusted test CA cannot be created.", exception);
        }
    }

    /** @return the authority's certificate in PEM, the root a client trusts */
    public Path caCertificate() {
        return this.directory.resolve("ca.pem");
    }

    /** @return the server certificate in PEM, signed by the authority, naming {@link #SERVER_NAMES} */
    public Path serverCertificate() {
        return this.directory.resolve("server.pem");
    }

    /** @return the server's private key in PEM (PKCS #8), readable by its owner only */
    public Path serverKey() {
        return this.directory.resolve("server.key");
    }

    /** @return the server's key and certificate chain as a PKCS12 key store, its password {@link #keystorePassword()} */
    public Path serverKeystore() {
        return this.directory.resolve(KEYSTORE_FILE);
    }

    /**
     * The key store's password, random per machine and kept in a file only its owner may read, as a secret reference
     * would hold it (ADR-137).
     *
     * @return the password
     */
    public String keystorePassword() {
        try {
            return Files.readString(this.directory.resolve(KEYSTORE_PASSWORD_FILE));
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static boolean current(final Path directory) {
        final Path stamp = directory.resolve("valid-until");
        try {
            return Files.exists(directory.resolve(KEYSTORE_FILE)) && Files.exists(directory.resolve(KEYSTORE_PASSWORD_FILE))
                    && Files.exists(stamp)
                    && String.join(",", SERVER_NAMES).equals(Files.readString(directory.resolve(NAMES_FILE)).strip())
                    && Instant.parse(Files.readString(stamp).strip()).isAfter(Instant.now().plus(RENEW_BEFORE));
        } catch (final IOException | RuntimeException _) {
            return false;
        }
    }

    private static void create(final Path directory, final boolean bothEnds) {
        try {
            Files.createDirectories(directory);
            final KeyPair authorityKeys = keyPair();
            final X509Certificate authority = authorityCertificate(authorityKeys, "CN=DDC Test CA");
            final KeyPair serverKeys = keyPair();
            final X509Certificate server = serverCertificate(serverKeys, authority, authorityKeys.getPrivate(),
                    bothEnds);
            write(directory, "ca.pem", pem(authority));
            write(directory, "server.pem", pem(server));
            write(directory, "server.key", pem(serverKeys.getPrivate()));
            final char[] password = randomPassword();
            write(directory, KEYSTORE_PASSWORD_FILE, new String(password));
            final KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(null, null);
            store.setKeyEntry(KEYSTORE_ALIAS, serverKeys.getPrivate(), password, new Certificate[] { server, authority });
            final Path written = Files.createTempFile(directory, "keystore", ".tmp");
            setOwnerOnly(written);
            try (OutputStream output = Files.newOutputStream(written)) {
                store.store(output, password);
            }
            Files.move(written, directory.resolve(KEYSTORE_FILE), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            write(directory, NAMES_FILE, String.join(",", SERVER_NAMES));
            write(directory, "valid-until", server.getNotAfter().toInstant().toString());
        } catch (final IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (final GeneralSecurityException | OperatorCreationException exception) {
            throw new IllegalStateException("The test CA cannot be created.", exception);
        }
    }

    private static char[] randomPassword() {
        final byte[] random = new byte[24];
        RANDOM.nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random).toCharArray();
    }

    private static Time time(final Instant instant) {
        return new Time(new ASN1UTCTime(UTC_TIME.format(instant)));
    }

    private static KeyPair keyPair() throws GeneralSecurityException {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048, RANDOM);
        return generator.generateKeyPair();
    }

    private static X509Certificate authorityCertificate(final KeyPair keys, final String subject)
            throws GeneralSecurityException, OperatorCreationException, IOException {
        final X500Name name = new X500Name(subject);
        final Instant now = Instant.now();
        final X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(name, serial(),
                time(now.minus(Duration.ofHours(1))), time(now.plus(VALIDITY)), name, keys.getPublic());
        final JcaX509ExtensionUtils extensions = new JcaX509ExtensionUtils();
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
        builder.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        builder.addExtension(Extension.subjectKeyIdentifier, false,
                extensions.createSubjectKeyIdentifier(keys.getPublic()));
        return sign(builder, keys.getPrivate());
    }

    private static X509Certificate serverCertificate(final KeyPair keys, final X509Certificate authority,
            final PrivateKey authorityKey, final boolean bothEnds) throws GeneralSecurityException, OperatorCreationException, IOException {
        final Instant now = Instant.now();
        final X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                X500Name.getInstance(authority.getSubjectX500Principal().getEncoded()), serial(),
                time(now.minus(Duration.ofHours(1))), time(now.plus(VALIDITY)), new X500Name("CN=localhost"),
                keys.getPublic());
        final JcaX509ExtensionUtils extensions = new JcaX509ExtensionUtils();
        final GeneralName[] names = new GeneralName[SERVER_NAMES.size() + 1];
        for (int index = 0; index < SERVER_NAMES.size(); index++) {
            names[index] = new GeneralName(GeneralName.dNSName, SERVER_NAMES.get(index));
        }
        names[SERVER_NAMES.size()] = new GeneralName(GeneralName.iPAddress, "127.0.0.1");
        builder.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(names));
        builder.addExtension(Extension.basicConstraints, true, new BasicConstraints(false));
        builder.addExtension(Extension.keyUsage, true,
                new KeyUsage(KeyUsage.digitalSignature | KeyUsage.keyEncipherment));
        builder.addExtension(Extension.extendedKeyUsage, false, bothEnds
                ? new ExtendedKeyUsage(new KeyPurposeId[] { KeyPurposeId.id_kp_serverAuth, KeyPurposeId.id_kp_clientAuth })
                : new ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth));
        builder.addExtension(Extension.authorityKeyIdentifier, false,
                extensions.createAuthorityKeyIdentifier(authority));
        return sign(builder, authorityKey);
    }

    private static X509Certificate sign(final X509v3CertificateBuilder builder, final PrivateKey key)
            throws GeneralSecurityException, OperatorCreationException {
        return new JcaX509CertificateConverter().getCertificate(builder.build(new JcaContentSignerBuilder(SIGNATURE)
                .build(key)));
    }

    private static BigInteger serial() {
        return new BigInteger(64, RANDOM);
    }

    private static String pem(final Object object) throws IOException {
        final StringWriter text = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(text)) {
            writer.writeObject(object instanceof PrivateKey key
                    ? new org.bouncycastle.openssl.jcajce.JcaPKCS8Generator(key, null) : object);
        }
        return text.toString();
    }

    private static void write(final Path directory, final String name, final String content) throws IOException {
        final Path written = Files.createTempFile(directory, name, ".tmp");
        setOwnerOnly(written);
        Files.writeString(written, content);
        Files.move(written, directory.resolve(name), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);
    }

    private static void setOwnerOnly(final Path file) throws IOException {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (final UnsupportedOperationException _) {
            // a file system without POSIX permissions keeps its defaults
        }
    }

    private static final class Holder {
        private static final TestCertificateAuthority SHARED = in(
                Path.of(System.getProperty(TEMPORARY_DIRECTORY), "ddc-test-ca"));
        private static final TestCertificateAuthority GATEWAYS = in(
                Path.of(System.getProperty(TEMPORARY_DIRECTORY), "ddc-test-gateway-ca"));
        private static final TestCertificateAuthority INSTANCES = in(
                Path.of(System.getProperty(TEMPORARY_DIRECTORY), "ddc-test-instances-ca"), true);
    }
}
