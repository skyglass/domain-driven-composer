/*
 * The gateway's own statements (ADR-66), recognized before a statement reaches any database plugin, and the same for
 * every database: they list the declarations and registrations, and recognize the removed declaration statements only
 * to refuse them, since a schema needs no declaration (ADR-173). Keywords are case-insensitive.
 */
grammar GatewayStatements;

options { caseInsensitive = true; }

statement
    : (createSchema | dropSchema | showSchemas) SEMI? EOF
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
AT      : 'AT';
SEMI    : ';';

IDENTIFIER        : [A-Z_] [A-Z_0-9$]*;
QUOTED_IDENTIFIER : '"' ('""' | ~'"')+ '"';

WHITESPACE    : [ \t\r\n]+ -> skip;
LINE_COMMENT  : '--' ~[\r\n]* -> skip;
BLOCK_COMMENT : '/*' .*? '*/' -> skip;
