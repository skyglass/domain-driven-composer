/*
 * The statements of PostgreSQL that the gateway analyzes (ADR-178): their kind and every relation they name.
 *
 * Reads and writes are parsed in full, with joins, common table expressions, and subqueries in every expression;
 * structure statements are parsed far enough to find every relation they name; transaction control and session
 * settings are recognized by their leading keywords. Anything outside this grammar fails to parse and is analyzed as
 * UNRECOGNIZED, so the analysis is conservative by construction. Expressions are parsed without precedence, because
 * only the relations they name matter here.
 */
grammar PostgresqlStatement;

options { caseInsensitive = true; }

// ---------------------------------------------------------------------------------------------------------------
// A request: one statement or several, separated by semicolons.
// ---------------------------------------------------------------------------------------------------------------

script
    : statement? (SEMI statement?)* EOF
    ;

statement
    : sessionStatement
    | queryStatement
    | insertStatement
    | updateStatement
    | deleteStatement
    | mergeStatement
    | copyStatement
    | truncateStatement
    | createTableStatement
    | createViewStatement
    | createIndexStatement
    | createSequenceStatement
    | alterStatement
    | dropStatement
    ;

sessionStatement
    : (BEGIN | START TRANSACTION | COMMIT | END | ROLLBACK | ABORT | SAVEPOINT | RELEASE | SET | RESET | SHOW
      | DISCARD | DEALLOCATE | LISTEN | UNLISTEN | NOTIFY) ~SEMI*
    ;

// ---------------------------------------------------------------------------------------------------------------
// Reads.
// ---------------------------------------------------------------------------------------------------------------

queryStatement
    : withClause? queryExpression
    ;

queryExpression
    : queryTerm (setOperator queryTerm)* orderBy? limitClause* lockingClause*
    ;

setOperator
    : (UNION | INTERSECT | EXCEPT) (ALL | DISTINCT)?
    ;

queryTerm
    : selectCore
    | valuesClause
    | TABLE ONLY? relation STAR?
    | LPAREN queryStatement RPAREN
    ;

selectCore
    : SELECT (ALL | DISTINCT (ON LPAREN exprList RPAREN)?)? selectList? intoClause? fromClause? whereClause? groupBy?
      havingClause? windowClause?
    ;

selectList
    : selectItem (COMMA selectItem)*
    ;

selectItem
    : STAR
    | expr (AS? identifier)?
    ;

intoClause
    : INTO (TEMPORARY | TEMP | UNLOGGED)? TABLE? relation
    ;

fromClause
    : FROM fromItem (COMMA fromItem)*
    ;

fromItem
    : fromPrimary joinPart*
    ;

fromPrimary
    : LATERAL? functionCall (WITH ORDINALITY)? tableAlias?
    | ONLY? relation STAR? tableAlias?
    | LATERAL? LPAREN queryStatement RPAREN tableAlias?
    | LPAREN fromItem RPAREN tableAlias?
    ;

tableAlias
    : AS? identifier columnList?
    ;

joinPart
    : CROSS JOIN fromPrimary
    | NATURAL? joinType? JOIN fromPrimary (ON expr | USING columnList (AS identifier)?)?
    ;

joinType
    : INNER
    | (LEFT | RIGHT | FULL) OUTER?
    ;

whereClause
    : WHERE expr
    ;

groupBy
    : GROUP BY (ALL | DISTINCT)? groupItem (COMMA groupItem)*
    ;

groupItem
    : GROUPING SETS LPAREN groupItem (COMMA groupItem)* RPAREN
    | expr
    ;

havingClause
    : HAVING expr
    ;

windowClause
    : WINDOW identifier AS LPAREN windowSpec RPAREN (COMMA identifier AS LPAREN windowSpec RPAREN)*
    ;

windowSpec
    : identifier? (PARTITION BY exprList)? orderBy? frameClause?
    ;

frameClause
    : (ROWS | RANGE | GROUPS) ~(LPAREN | RPAREN)+
    ;

orderBy
    : ORDER BY sortItem (COMMA sortItem)*
    ;

sortItem
    : expr (ASC | DESC | USING (OPERATOR | EQ | STAR))? (NULLS (FIRST | LAST))?
    ;

limitClause
    : LIMIT (ALL | expr)
    | OFFSET expr (ROW | ROWS)?
    | FETCH (FIRST | NEXT) expr? (ROW | ROWS) (ONLY | WITH TIES)
    ;

lockingClause
    : FOR (UPDATE | NO KEY UPDATE | SHARE | KEY SHARE) (OF identifier (COMMA identifier)*)? (NOWAIT | SKIP_ LOCKED)?
    ;

valuesClause
    : VALUES LPAREN exprList RPAREN (COMMA LPAREN exprList RPAREN)*
    ;

withClause
    : WITH RECURSIVE? commonTableExpression (COMMA commonTableExpression)*
    ;

commonTableExpression
    : identifier columnList? AS (NOT? MATERIALIZED)? LPAREN innerStatement RPAREN
    ;

innerStatement
    : queryStatement
    | insertStatement
    | updateStatement
    | deleteStatement
    | mergeStatement
    ;

// ---------------------------------------------------------------------------------------------------------------
// Writes.
// ---------------------------------------------------------------------------------------------------------------

insertStatement
    : withClause? INSERT INTO relation (AS identifier)? columnList? insertSource onConflict? returning?
    ;

insertSource
    : DEFAULT VALUES
    | (OVERRIDING (SYSTEM | USER) VALUE)? queryStatement
    ;

onConflict
    : ON CONFLICT (LPAREN exprList RPAREN whereClause? | ON CONSTRAINT identifier)? DO (NOTHING
      | UPDATE SET assignments whereClause?)
    ;

returning
    : RETURNING selectList
    ;

updateStatement
    : withClause? UPDATE ONLY? relation STAR? tableAlias? SET assignments fromClause? (WHERE (CURRENT OF identifier
      | expr))? returning?
    ;

assignments
    : assignment (COMMA assignment)*
    ;

assignment
    : (qualifiedName (LBRACKET expr RBRACKET)? | columnList) (EQ | OPERATOR) expr
    ;

deleteStatement
    : withClause? DELETE FROM ONLY? relation STAR? tableAlias? (USING fromItem (COMMA fromItem)*)? (WHERE (CURRENT OF
      identifier | expr))? returning?
    ;

mergeStatement
    : withClause? MERGE INTO ONLY? relation tableAlias? USING fromPrimary ON expr mergeWhen+ returning?
    ;

mergeWhen
    : WHEN NOT? MATCHED (BY (SOURCE | TARGET))? (AND expr)? THEN mergeAction
    ;

mergeAction
    : UPDATE SET assignments
    | DELETE
    | INSERT columnList? (OVERRIDING (SYSTEM | USER) VALUE)? (VALUES LPAREN exprList RPAREN | DEFAULT VALUES)
    | DO NOTHING
    ;

copyStatement
    : COPY (relation columnList? | LPAREN innerStatement RPAREN) copyDirection ~SEMI*
    ;

copyDirection
    : FROM
    | TO
    ;

// ---------------------------------------------------------------------------------------------------------------
// Structures: every relation they name, the rest as balanced tokens.
// ---------------------------------------------------------------------------------------------------------------

truncateStatement
    : TRUNCATE TABLE? ONLY? relation STAR? (COMMA ONLY? relation STAR?)* (RESTART IDENTITY | CONTINUE IDENTITY)?
      (CASCADE | RESTRICT)?
    ;

createTableStatement
    : CREATE (OR REPLACE)? (TEMPORARY | TEMP | UNLOGGED)? TABLE (IF NOT EXISTS)? relation structureToken*
      (AS queryStatement (WITH NO? DATA)?)?
    ;

createViewStatement
    : CREATE (OR REPLACE)? (TEMPORARY | TEMP)? RECURSIVE? MATERIALIZED? VIEW (IF NOT EXISTS)? relation columnList?
      (WITH LPAREN nestedToken* RPAREN)? AS queryStatement (WITH (CASCADED | LOCAL)? CHECK OPTION | WITH NO? DATA)?
    ;

createIndexStatement
    : CREATE UNIQUE? INDEX CONCURRENTLY? (IF NOT EXISTS)? identifier? ON ONLY? relation structureToken*
    ;

createSequenceStatement
    : CREATE (TEMPORARY | TEMP | UNLOGGED)? SEQUENCE (IF NOT EXISTS)? relation structureToken*
    ;

alterStatement
    : ALTER (TABLE | VIEW | MATERIALIZED VIEW | SEQUENCE | INDEX) (IF EXISTS)? ONLY? relation STAR? structureToken*
    ;

dropStatement
    : DROP (TABLE | VIEW | MATERIALIZED VIEW | SEQUENCE | INDEX CONCURRENTLY?) (IF EXISTS)? relation (COMMA relation)*
      (CASCADE | RESTRICT)?
    ;

// A token of a structure statement at its top level: never AS, which starts the query of CREATE TABLE ... AS.
structureToken
    : relationReference
    | LPAREN nestedToken* RPAREN
    | ~(LPAREN | RPAREN | SEMI | AS)
    ;

// A token inside parentheses of a structure statement.
nestedToken
    : relationReference
    | LPAREN nestedToken* RPAREN
    | ~(LPAREN | RPAREN)
    ;

relationReference
    : (REFERENCES | LIKE | PARTITION OF) relation
    | INHERITS LPAREN relation (COMMA relation)* RPAREN
    ;

// ---------------------------------------------------------------------------------------------------------------
// Expressions, without precedence.
// ---------------------------------------------------------------------------------------------------------------

exprList
    : expr (COMMA expr)*
    ;

expr
    : exprTerm exprTail*
    ;

exprTail
    : (OPERATOR | STAR | EQ | AND | OR) exprTerm
    | IS NOT? (NULL | TRUE | FALSE | UNKNOWN | DISTINCT FROM exprTerm)
    | ISNULL
    | NOTNULL
    | NOT? (IN | LIKE | ILIKE | SIMILAR TO | BETWEEN SYMMETRIC?) exprTerm (ESCAPE exprTerm)?
    | AT TIME ZONE exprTerm
    | COLLATE qualifiedName
    ;

exprTerm
    : (OPERATOR | NOT)* primary postfix*
    ;

postfix
    : TYPECAST typeName
    | LBRACKET expr? (COLON expr?)? RBRACKET
    | DOT (identifier | STAR)
    ;

primary
    : literal
    | PARAM
    | LPAREN queryStatement RPAREN
    | LPAREN exprList RPAREN
    | EXISTS LPAREN queryStatement RPAREN
    | ARRAY (LBRACKET exprList? RBRACKET | LPAREN queryStatement RPAREN)
    | LBRACKET exprList? RBRACKET
    | CASE expr? (WHEN expr THEN expr)+ (ELSE expr)? END
    | CAST LPAREN expr AS typeName RPAREN
    | (ANY | ALL | SOME) LPAREN (queryStatement | expr) RPAREN
    | ROW LPAREN exprList? RPAREN
    | INTERVAL STRING
    | functionCall
    | qualifiedName STRING
    | qualifiedName
    | DEFAULT
    ;

functionCall
    : functionName LPAREN (STAR | (DISTINCT | ALL)? functionArguments orderBy?)? RPAREN (WITHIN GROUP LPAREN orderBy
      RPAREN)? (FILTER LPAREN WHERE expr RPAREN)? (OVER (identifier | LPAREN windowSpec RPAREN))?
    ;

functionName
    : qualifiedName
    | LEFT
    | RIGHT
    ;

functionArguments
    : functionArgument ((COMMA | FROM | FOR | IN | PLACING) functionArgument)*
    ;

functionArgument
    : queryStatement
    | (BOTH | LEADING | TRAILING) expr?
    | (identifier (NAMED_ARGUMENT | ASSIGN))? expr
    ;

typeName
    : qualifiedName (PRECISION | VARYING)? (LPAREN exprList RPAREN)? ((WITH | WITHOUT) TIME ZONE)? (LBRACKET
      NUMBER? RBRACKET)*
    ;

literal
    : STRING
    | NUMBER
    | TRUE
    | FALSE
    | NULL
    ;

columnList
    : LPAREN identifier (COMMA identifier)* RPAREN
    ;

relation
    : qualifiedName
    ;

qualifiedName
    : identifier (DOT identifier)*
    ;

identifier
    : IDENTIFIER
    | QUOTED_IDENTIFIER
    | nonReservedKeyword
    ;

// Keywords of this grammar that PostgreSQL also accepts as names.
nonReservedKeyword
    : ABORT | BEGIN | BY | CASCADE | CASCADED | COMMIT | CONCURRENTLY | CONFLICT | CONTINUE | COPY | DATA | DEALLOCATE
    | DELETE | DISCARD | ESCAPE | FILTER | FIRST | GROUPING | GROUPS | IDENTITY | IF | INDEX | INHERITS | INSERT | KEY
    | LAST | LISTEN | LOCAL | LOCKED | MATCHED | MATERIALIZED | MERGE | NEXT | NO | NOTHING | NOTIFY | NOWAIT | NULLS
    | OF | OPTION | ORDINALITY | OVER | OVERRIDING | PARTITION | PRECISION | RANGE | RECURSIVE | RELEASE | REPLACE
    | RESET | RESTART | RESTRICT | ROLLBACK | ROW | ROWS | SAVEPOINT | SEQUENCE | SET | SETS | SHARE | SHOW | SKIP_
    | SOURCE | START | SYSTEM | TARGET | TEMP | TEMPORARY | TIES | TIME | TRANSACTION | UNKNOWN | UNLISTEN | UNLOGGED
    | UPDATE | VALUE | VARYING | VIEW | WITHIN | WITHOUT | ZONE
    ;

// ---------------------------------------------------------------------------------------------------------------
// Tokens.
// ---------------------------------------------------------------------------------------------------------------

ABORT: 'ABORT'; ALL: 'ALL'; ALTER: 'ALTER'; AND: 'AND'; ANY: 'ANY'; ARRAY: 'ARRAY'; AS: 'AS'; ASC: 'ASC'; AT: 'AT';
BEGIN: 'BEGIN'; BETWEEN: 'BETWEEN'; BOTH: 'BOTH'; BY: 'BY'; CASCADE: 'CASCADE'; CASCADED: 'CASCADED'; CASE: 'CASE';
CAST: 'CAST'; CHECK: 'CHECK'; COLLATE: 'COLLATE'; COMMIT: 'COMMIT'; CONCURRENTLY: 'CONCURRENTLY'; CONFLICT: 'CONFLICT';
CONSTRAINT: 'CONSTRAINT'; CONTINUE: 'CONTINUE'; COPY: 'COPY'; CREATE: 'CREATE'; CROSS: 'CROSS'; CURRENT: 'CURRENT';
DATA: 'DATA'; DEALLOCATE: 'DEALLOCATE'; DEFAULT: 'DEFAULT'; DELETE: 'DELETE'; DESC: 'DESC'; DISCARD: 'DISCARD';
DISTINCT: 'DISTINCT'; DO: 'DO'; DROP: 'DROP'; ELSE: 'ELSE'; END: 'END'; ESCAPE: 'ESCAPE'; EXCEPT: 'EXCEPT';
EXISTS: 'EXISTS'; FALSE: 'FALSE'; FETCH: 'FETCH'; FILTER: 'FILTER'; FIRST: 'FIRST'; FOR: 'FOR'; FROM: 'FROM';
FULL: 'FULL'; GROUP: 'GROUP'; GROUPING: 'GROUPING'; GROUPS: 'GROUPS'; HAVING: 'HAVING'; IDENTITY: 'IDENTITY'; IF: 'IF';
ILIKE: 'ILIKE'; IN: 'IN'; INDEX: 'INDEX'; INHERITS: 'INHERITS'; INNER: 'INNER'; INSERT: 'INSERT';
INTERSECT: 'INTERSECT'; INTERVAL: 'INTERVAL'; INTO: 'INTO'; IS: 'IS'; ISNULL: 'ISNULL'; JOIN: 'JOIN'; KEY: 'KEY';
LAST: 'LAST'; LATERAL: 'LATERAL'; LEADING: 'LEADING'; LEFT: 'LEFT'; LIKE: 'LIKE'; LIMIT: 'LIMIT'; LISTEN: 'LISTEN';
LOCAL: 'LOCAL'; LOCKED: 'LOCKED'; MATCHED: 'MATCHED'; MATERIALIZED: 'MATERIALIZED'; MERGE: 'MERGE';
NATURAL: 'NATURAL'; NEXT: 'NEXT'; NO: 'NO'; NOT: 'NOT'; NOTHING: 'NOTHING'; NOTIFY: 'NOTIFY'; NOTNULL: 'NOTNULL';
NOWAIT: 'NOWAIT'; NULL: 'NULL'; NULLS: 'NULLS'; OF: 'OF'; OFFSET: 'OFFSET'; ON: 'ON'; ONLY: 'ONLY'; OPTION: 'OPTION';
OR: 'OR'; ORDER: 'ORDER'; ORDINALITY: 'ORDINALITY'; OUTER: 'OUTER'; OVER: 'OVER'; OVERRIDING: 'OVERRIDING';
PARTITION: 'PARTITION'; PLACING: 'PLACING'; PRECISION: 'PRECISION'; RANGE: 'RANGE'; RECURSIVE: 'RECURSIVE';
REFERENCES: 'REFERENCES'; RELEASE: 'RELEASE'; REPLACE: 'REPLACE'; RESET: 'RESET'; RESTART: 'RESTART';
RESTRICT: 'RESTRICT'; RETURNING: 'RETURNING'; RIGHT: 'RIGHT'; ROLLBACK: 'ROLLBACK'; ROW: 'ROW'; ROWS: 'ROWS';
SAVEPOINT: 'SAVEPOINT'; SELECT: 'SELECT'; SEQUENCE: 'SEQUENCE'; SET: 'SET'; SETS: 'SETS'; SHARE: 'SHARE';
SHOW: 'SHOW'; SIMILAR: 'SIMILAR'; SKIP_: 'SKIP'; SOME: 'SOME'; SOURCE: 'SOURCE'; START: 'START';
SYMMETRIC: 'SYMMETRIC'; SYSTEM: 'SYSTEM'; TABLE: 'TABLE'; TARGET: 'TARGET'; TEMP: 'TEMP'; TEMPORARY: 'TEMPORARY';
THEN: 'THEN'; TIES: 'TIES'; TIME: 'TIME'; TO: 'TO'; TRAILING: 'TRAILING'; TRANSACTION: 'TRANSACTION';
TRUE: 'TRUE'; TRUNCATE: 'TRUNCATE'; UNION: 'UNION'; UNIQUE: 'UNIQUE'; UNKNOWN: 'UNKNOWN'; UNLISTEN: 'UNLISTEN';
UNLOGGED: 'UNLOGGED'; UPDATE: 'UPDATE'; USER: 'USER'; USING: 'USING'; VALUE: 'VALUE'; VALUES: 'VALUES';
VARYING: 'VARYING'; VIEW: 'VIEW'; WHEN: 'WHEN'; WHERE: 'WHERE'; WINDOW: 'WINDOW'; WITH: 'WITH'; WITHIN: 'WITHIN';
WITHOUT: 'WITHOUT'; ZONE: 'ZONE';

SEMI: ';';
LPAREN: '(';
RPAREN: ')';
LBRACKET: '[';
RBRACKET: ']';
COMMA: ',';
DOT: '.';
TYPECAST: '::';
ASSIGN: ':=';
COLON: ':';
NAMED_ARGUMENT: '=>';
EQ: '=';
STAR: '*';

PARAM: '$' [0-9]+;

// An escape string, E'...', where a backslash escapes the next character.
STRING
    : 'E' '\'' ('\\' . | ~['\\] | '\'\'')* '\''
    | [BXN]? '\'' (~'\'' | '\'\'')* '\''
    | '$' TAG? '$' .*? '$' TAG? '$'
    ;

NUMBER: ([0-9] [0-9_]* ('.' [0-9]*)? | '.' [0-9]+) ('E' [+-]? [0-9]+)?;

IDENTIFIER: [a-z_\u0080-￿] [a-z_0-9$\u0080-￿]*;

QUOTED_IDENTIFIER: '"' (~'"' | '""')+ '"';

LINE_COMMENT: '--' ~[\r\n]* -> channel(HIDDEN);

BLOCK_COMMENT: '/*' (BLOCK_COMMENT | .)*? '*/' -> channel(HIDDEN);

WHITESPACE: [ \t\r\n\f]+ -> channel(HIDDEN);

OPERATOR: [+\-*/<>=~!@#%^&|`?]+;

// Any other character, so that the parser, not the lexer, refuses it.
UNEXPECTED: .;

fragment TAG: [a-z_] [a-z_0-9]*;
