package net.skycomposer.sgc.database.postgresql;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import net.skycomposer.sgc.database.spi.RelationName;
import net.skycomposer.sgc.database.spi.StatementAnalysis;
import net.skycomposer.sgc.database.spi.StatementKind;

class PostgresqlStatementAnalyzerTest {
    private final PostgresqlStatementAnalyzer analyzer = new PostgresqlStatementAnalyzer();

    @Test
    void itIsThePluginPostgresql() {
        assertThat(this.analyzer.name()).isEqualTo("postgresql");
    }

    // [utest -> dsn~postgresql-grammar-behind-a-statement-analyzer~1]
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', textBlock = """
            SELECT * FROM accounts.account                                                     | READ  | accounts.account
            select a.id from Accounts.Account a                                                | READ  | accounts.account
            SELECT * FROM "Accounts"."Big ""Account\"\"\"                                    | READ  | Accounts.Big "Account"
            SELECT * FROM bank.accounts.account                                                | READ  | accounts.account
            SELECT 1                                                                           | READ  |
            SELECT now(), current_date, count(*) FILTER (WHERE true) OVER (PARTITION BY 1)    | READ  |
            SELECT a.id, t.amount FROM account a JOIN accounts.account_owner t ON t.id = a.id | READ  | account, accounts.account_owner
            SELECT * FROM a LEFT OUTER JOIN b USING (id) CROSS JOIN c NATURAL JOIN d           | READ  | a, b, c, d
            SELECT * FROM a WHERE id IN (SELECT id FROM s.b) AND EXISTS (SELECT 1 FROM s.c)    | READ  | a, s.b, s.c
            SELECT (SELECT max(x) FROM s.m), CASE WHEN y > 0 THEN 1 ELSE 0 END FROM s.t        | READ  | s.m, s.t
            WITH recent AS (SELECT * FROM s.t) SELECT * FROM recent                            | READ  | s.t
            WITH RECURSIVE r(n) AS (VALUES (1) UNION ALL SELECT n + 1 FROM r) SELECT * FROM r  | READ  |
            SELECT * FROM s.a UNION SELECT * FROM s.b ORDER BY 1 LIMIT 10 OFFSET 5             | READ  | s.a, s.b
            SELECT extract(year FROM d), substring(x FROM 1 FOR 2), trim(both ' ' FROM x) FROM s.t | READ | s.t
            SELECT x::numeric(12,2), y::double precision, z::timestamp with time zone FROM s.t | READ  | s.t
            SELECT * FROM generate_series(1, 3) g, LATERAL (SELECT * FROM s.t WHERE t.n = g) l | READ  | s.t
            SELECT $1, ARRAY[1, 2], 'it''s', E'it\\'s', $$a 'b'$$ FROM s.t WHERE x = ANY ($2)   | READ  | s.t
            TABLE s.t                                                                          | READ  | s.t
            VALUES (1, 'a'), (2, 'b')                                                          | READ  |
            COPY s.t TO STDOUT                                                                 | READ  | s.t
            COPY (SELECT * FROM s.t) TO STDOUT WITH (FORMAT csv)                               | READ  | s.t
            SELECT * FROM s.t /* a comment */ -- another                                       | READ  | s.t
            INSERT INTO s.t (a, b) VALUES (1, DEFAULT), (2, 3) RETURNING a                     | WRITE | s.t
            INSERT INTO s.t SELECT * FROM s.u ON CONFLICT (a) DO UPDATE SET b = excluded.b    | WRITE | s.t, s.u
            INSERT INTO s.t DEFAULT VALUES ON CONFLICT DO NOTHING                              | WRITE | s.t
            UPDATE accounts.account SET balance = balance - 10 WHERE id = 42                  | WRITE | accounts.account
            UPDATE s.t x SET a=-1, (b, c) = (SELECT 1, 2) FROM s.u WHERE x.id = u.id           | WRITE | s.t, s.u
            DELETE FROM ONLY s.t USING s.u WHERE t.id = u.id RETURNING *                      | WRITE | s.t, s.u
            MERGE INTO s.t USING s.u ON t.id = u.id WHEN MATCHED THEN UPDATE SET a = u.a WHEN NOT MATCHED THEN INSERT (a) VALUES (u.a) | WRITE | s.t, s.u
            WITH moved AS (DELETE FROM s.a RETURNING *) INSERT INTO s.b SELECT * FROM moved   | WRITE | s.a, s.b
            WITH x AS (UPDATE s.a SET n = 1 RETURNING *) SELECT * FROM x                       | WRITE | s.a
            SELECT * FROM s.t WHERE id = 1 FOR UPDATE OF t SKIP LOCKED                         | WRITE | s.t
            COPY s.t (a, b) FROM STDIN                                                         | WRITE | s.t
            CREATE TABLE s.t (id bigint PRIMARY KEY, o bigint REFERENCES s.owner (id), CHECK (id > 0)) | DDL | s.t, s.owner
            CREATE TABLE IF NOT EXISTS s.t (LIKE s.u INCLUDING ALL) PARTITION BY RANGE (d)     | DDL   | s.t, s.u
            CREATE TABLE s.t_2026 PARTITION OF s.t FOR VALUES FROM ('2026-01-01') TO ('2027-01-01') | DDL | s.t_2026, s.t
            CREATE TABLE s.c (x int) INHERITS (s.p)                                            | DDL   | s.c, s.p
            CREATE TABLE s.copy AS SELECT * FROM s.t WITH NO DATA                              | DDL   | s.copy, s.t
            CREATE TEMP TABLE scratch (id int GENERATED ALWAYS AS IDENTITY)                    | DDL   | scratch
            CREATE OR REPLACE VIEW s.v AS SELECT * FROM s.t                                    | DDL   | s.v, s.t
            CREATE MATERIALIZED VIEW s.mv AS SELECT * FROM s.t WITH DATA                       | DDL   | s.mv, s.t
            CREATE UNIQUE INDEX CONCURRENTLY idx ON s.t (lower(name)) WHERE active             | DDL   | s.t
            CREATE SEQUENCE s.seq START 100 OWNED BY s.t.id                                    | DDL   | s.seq
            ALTER TABLE s.t ADD COLUMN o bigint REFERENCES s.owner                             | DDL   | s.t, s.owner
            DROP TABLE IF EXISTS s.a, s.b CASCADE                                              | DDL   | s.a, s.b
            TRUNCATE TABLE s.a, ONLY s.b RESTART IDENTITY                                      | DDL   | s.a, s.b
            SELECT a, b INTO TEMP backup FROM s.t                                              | DDL   | backup, s.t
            BEGIN                                                                              | SESSION |
            START TRANSACTION ISOLATION LEVEL SERIALIZABLE                                     | SESSION |
            SET search_path TO accounts, public                                                | SESSION |
            COMMIT                                                                             | SESSION |
            BEGIN; INSERT INTO s.t VALUES (1); COMMIT                                          | WRITE | s.t
            SELECT * FROM s.t; DROP TABLE s.u                                                  | DDL   | s.t, s.u
            ~~                                                                                 | SESSION |
            """)
    void itFindsTheKindAndEveryRelation(final String sql, final StatementKind kind, final String relations) {
        final StatementAnalysis analysis = this.analyzer.analyze(sql);
        assertThat(analysis.kind()).isEqualTo(kind);
        assertThat(analysis.relations()).containsExactlyInAnyOrderElementsOf(relations(relations));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', quoteCharacter = '~', textBlock = """
            CALL accounts.close_month()
            GRANT SELECT ON accounts.account TO teller
            CREATE FUNCTION f() RETURNS int AS $$ SELECT 1 $$ LANGUAGE sql
            VACUUM accounts.account
            SELECT 'unterminated
            SELECT * FROM
            INSERT INTO s.t VALUES (1)) garbage
            SELECT 1; CALL p()
            """)
    void aStatementOutsideTheGrammarIsUnrecognized(final String sql) {
        assertThat(this.analyzer.analyze(sql)).isEqualTo(StatementAnalysis.unrecognized());
    }

    // [utest -> dsn~buffered-asynchronous-writes~1]
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            INSERT INTO s.t (a) VALUES (1), ($1)                          | true
            UPDATE s.t SET a = a + 1 WHERE id = $1                        | true
            DELETE FROM s.t WHERE id = 3                                  | true
            MERGE INTO s.t USING s.u ON t.id = u.id WHEN MATCHED THEN DELETE | true
            INSERT INTO s.t (a) SELECT a FROM s.u                         | false
            INSERT INTO s.t (a) VALUES (1) RETURNING id                   | false
            DELETE FROM s.t RETURNING *                                   | false
            WITH d AS (DELETE FROM s.t RETURNING *) SELECT * FROM d       | false
            INSERT INTO s.t (a) VALUES (1); INSERT INTO s.t (a) VALUES (2) | false
            TRUNCATE s.t                                                  | false
            SELECT a FROM s.t                                             | false
            """)
    void aPlainWriteIsOneInsertOfValuesUpdateDeleteOrMergeWithoutReturning(final String sql, final boolean plain) {
        assertThat(this.analyzer.analyze(sql).plainWrite()).isEqualTo(plain);
    }

    private static Set<RelationName> relations(final String list) {
        if (list == null || list.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(list.split(",")).map(String::trim).map(name -> {
            final int dot = name.indexOf('.');
            return dot < 0 ? RelationName.of(null, name) : RelationName.of(name.substring(0, dot), name.substring(dot + 1));
        }).collect(Collectors.toSet());
    }
}
