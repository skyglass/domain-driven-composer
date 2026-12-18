/*
 * The gateway's own statements (ADR-66), recognized before a statement reaches any database plugin, and the same for
 * every database: they list the declarations and registrations, show the outcome of an asynchronous transaction, and
 * recognize the removed declaration statements only
 * to refuse them, since a schema needs no declaration (ADR-173). Keywords are case-insensitive.
 */
grammar GatewayStatements;

options { caseInsensitive = true; }

statement
    : (createSchema | dropSchema | showSchemas | showOutcome) SEMI? EOF
    ;

createSchema
    : CREATE GATEWAY SCHEMA schema=name (USING database=name)? (AT reference=name)?
    ;

dropSchema
    : DROP GATEWAY SCHEMA schema=name
    ;

showSchemas
    : SHOW GATEWAY SCHEMAS
    ;

showOutcome
    : SHOW GATEWAY OUTCOME asked=STRING (WAIT duration=STRING)?
    ;

name
    : IDENTIFIER
    | QUOTED_IDENTIFIER
    ;

CREATE  : 'CREATE';
DROP    : 'DROP';
SHOW    : 'SHOW';
GATEWAY : 'GATEWAY';
SCHEMAS : 'SCHEMAS';
SCHEMA  : 'SCHEMA';
USING   : 'USING';
OUTCOME : 'OUTCOME';
WAIT    : 'WAIT';
AT      : 'AT';
SEMI    : ';';

IDENTIFIER        : [A-Z_] [A-Z_0-9$]*;
QUOTED_IDENTIFIER : '"' ('""' | ~'"')+ '"';
STRING            : '\'' ('\'\'' | ~'\'')* '\'';

WHITESPACE    : [ \t\r\n]+ -> skip;
LINE_COMMENT  : '--' ~[\r\n]* -> skip;
BLOCK_COMMENT : '/*' .*? '*/' -> skip;
