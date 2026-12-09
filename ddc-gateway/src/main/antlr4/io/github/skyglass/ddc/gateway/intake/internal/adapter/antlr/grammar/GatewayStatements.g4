/*
 * The gateway's own statements (ADR-66), recognized before a statement reaches any database plugin, and the same for
 * every database: they declare how the gateway treats a schema, end a declaration, or list the declarations (ADR-173).
 * Keywords are case-insensitive; a name is folded to lower case unless it is quoted, as in SQL.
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
