package io.github.skyglass.ddc.jdbc;

import java.sql.SQLException;
import java.util.Properties;

/**
 * The plain values of {@code java.sql.DatabaseMetaData}, as the provider's database's own driver answers them: recorded
 * by a probe into {@code <provider>-database-metadata.properties}, one entry per method; generated from the JDK's
 * interface with the probe's list of methods, so that every plain value has its recorded answer.
 */
abstract class RecordedDatabaseMetaData implements UnsupportedDatabaseMetaDataMethods {
    private final Properties recorded;

    RecordedDatabaseMetaData(final Properties recorded) {
        this.recorded = recorded;
    }

    abstract String recorded(Properties values, String method) throws SQLException;

    @Override
    public boolean allProceduresAreCallable() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "allProceduresAreCallable"));
    }

    @Override
    public boolean allTablesAreSelectable() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "allTablesAreSelectable"));
    }

    @Override
    public boolean autoCommitFailureClosesAllResultSets() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "autoCommitFailureClosesAllResultSets"));
    }

    @Override
    public boolean dataDefinitionCausesTransactionCommit() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "dataDefinitionCausesTransactionCommit"));
    }

    @Override
    public boolean dataDefinitionIgnoredInTransactions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "dataDefinitionIgnoredInTransactions"));
    }

    @Override
    public boolean doesMaxRowSizeIncludeBlobs() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "doesMaxRowSizeIncludeBlobs"));
    }

    @Override
    public boolean generatedKeyAlwaysReturned() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "generatedKeyAlwaysReturned"));
    }

    @Override
    public String getCatalogSeparator() throws SQLException {
        return recorded(this.recorded, "getCatalogSeparator");
    }

    @Override
    public String getCatalogTerm() throws SQLException {
        return recorded(this.recorded, "getCatalogTerm");
    }

    @Override
    public int getDatabaseMajorVersion() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getDatabaseMajorVersion"));
    }

    @Override
    public int getDatabaseMinorVersion() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getDatabaseMinorVersion"));
    }

    @Override
    public String getDatabaseProductName() throws SQLException {
        return recorded(this.recorded, "getDatabaseProductName");
    }

    @Override
    public String getDatabaseProductVersion() throws SQLException {
        return recorded(this.recorded, "getDatabaseProductVersion");
    }

    @Override
    public int getDefaultTransactionIsolation() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getDefaultTransactionIsolation"));
    }

    @Override
    public String getExtraNameCharacters() throws SQLException {
        return recorded(this.recorded, "getExtraNameCharacters");
    }

    @Override
    public String getIdentifierQuoteString() throws SQLException {
        return recorded(this.recorded, "getIdentifierQuoteString");
    }

    @Override
    public int getJDBCMajorVersion() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getJDBCMajorVersion"));
    }

    @Override
    public int getJDBCMinorVersion() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getJDBCMinorVersion"));
    }

    @Override
    public int getMaxBinaryLiteralLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxBinaryLiteralLength"));
    }

    @Override
    public int getMaxCatalogNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxCatalogNameLength"));
    }

    @Override
    public int getMaxCharLiteralLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxCharLiteralLength"));
    }

    @Override
    public int getMaxColumnNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxColumnNameLength"));
    }

    @Override
    public int getMaxColumnsInGroupBy() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxColumnsInGroupBy"));
    }

    @Override
    public int getMaxColumnsInIndex() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxColumnsInIndex"));
    }

    @Override
    public int getMaxColumnsInOrderBy() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxColumnsInOrderBy"));
    }

    @Override
    public int getMaxColumnsInSelect() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxColumnsInSelect"));
    }

    @Override
    public int getMaxColumnsInTable() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxColumnsInTable"));
    }

    @Override
    public int getMaxConnections() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxConnections"));
    }

    @Override
    public int getMaxCursorNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxCursorNameLength"));
    }

    @Override
    public int getMaxIndexLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxIndexLength"));
    }

    @Override
    public long getMaxLogicalLobSize() throws SQLException {
        return Long.parseLong(recorded(this.recorded, "getMaxLogicalLobSize"));
    }

    @Override
    public int getMaxProcedureNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxProcedureNameLength"));
    }

    @Override
    public int getMaxRowSize() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxRowSize"));
    }

    @Override
    public int getMaxSchemaNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxSchemaNameLength"));
    }

    @Override
    public int getMaxStatementLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxStatementLength"));
    }

    @Override
    public int getMaxStatements() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxStatements"));
    }

    @Override
    public int getMaxTableNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxTableNameLength"));
    }

    @Override
    public int getMaxTablesInSelect() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxTablesInSelect"));
    }

    @Override
    public int getMaxUserNameLength() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getMaxUserNameLength"));
    }

    @Override
    public String getNumericFunctions() throws SQLException {
        return recorded(this.recorded, "getNumericFunctions");
    }

    @Override
    public String getProcedureTerm() throws SQLException {
        return recorded(this.recorded, "getProcedureTerm");
    }

    @Override
    public int getResultSetHoldability() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getResultSetHoldability"));
    }

    @Override
    public String getSQLKeywords() throws SQLException {
        return recorded(this.recorded, "getSQLKeywords");
    }

    @Override
    public int getSQLStateType() throws SQLException {
        return Integer.parseInt(recorded(this.recorded, "getSQLStateType"));
    }

    @Override
    public String getSchemaTerm() throws SQLException {
        return recorded(this.recorded, "getSchemaTerm");
    }

    @Override
    public String getSearchStringEscape() throws SQLException {
        return recorded(this.recorded, "getSearchStringEscape");
    }

    @Override
    public String getStringFunctions() throws SQLException {
        return recorded(this.recorded, "getStringFunctions");
    }

    @Override
    public String getSystemFunctions() throws SQLException {
        return recorded(this.recorded, "getSystemFunctions");
    }

    @Override
    public String getTimeDateFunctions() throws SQLException {
        return recorded(this.recorded, "getTimeDateFunctions");
    }

    @Override
    public boolean isCatalogAtStart() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "isCatalogAtStart"));
    }

    @Override
    public boolean locatorsUpdateCopy() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "locatorsUpdateCopy"));
    }

    @Override
    public boolean nullPlusNonNullIsNull() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "nullPlusNonNullIsNull"));
    }

    @Override
    public boolean nullsAreSortedAtEnd() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "nullsAreSortedAtEnd"));
    }

    @Override
    public boolean nullsAreSortedAtStart() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "nullsAreSortedAtStart"));
    }

    @Override
    public boolean nullsAreSortedHigh() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "nullsAreSortedHigh"));
    }

    @Override
    public boolean nullsAreSortedLow() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "nullsAreSortedLow"));
    }

    @Override
    public boolean storesLowerCaseIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "storesLowerCaseIdentifiers"));
    }

    @Override
    public boolean storesLowerCaseQuotedIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "storesLowerCaseQuotedIdentifiers"));
    }

    @Override
    public boolean storesMixedCaseIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "storesMixedCaseIdentifiers"));
    }

    @Override
    public boolean storesMixedCaseQuotedIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "storesMixedCaseQuotedIdentifiers"));
    }

    @Override
    public boolean storesUpperCaseIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "storesUpperCaseIdentifiers"));
    }

    @Override
    public boolean storesUpperCaseQuotedIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "storesUpperCaseQuotedIdentifiers"));
    }

    @Override
    public boolean supportsANSI92EntryLevelSQL() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsANSI92EntryLevelSQL"));
    }

    @Override
    public boolean supportsANSI92FullSQL() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsANSI92FullSQL"));
    }

    @Override
    public boolean supportsANSI92IntermediateSQL() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsANSI92IntermediateSQL"));
    }

    @Override
    public boolean supportsAlterTableWithAddColumn() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsAlterTableWithAddColumn"));
    }

    @Override
    public boolean supportsAlterTableWithDropColumn() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsAlterTableWithDropColumn"));
    }

    @Override
    public boolean supportsBatchUpdates() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsBatchUpdates"));
    }

    @Override
    public boolean supportsCatalogsInDataManipulation() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCatalogsInDataManipulation"));
    }

    @Override
    public boolean supportsCatalogsInIndexDefinitions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCatalogsInIndexDefinitions"));
    }

    @Override
    public boolean supportsCatalogsInPrivilegeDefinitions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCatalogsInPrivilegeDefinitions"));
    }

    @Override
    public boolean supportsCatalogsInProcedureCalls() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCatalogsInProcedureCalls"));
    }

    @Override
    public boolean supportsCatalogsInTableDefinitions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCatalogsInTableDefinitions"));
    }

    @Override
    public boolean supportsColumnAliasing() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsColumnAliasing"));
    }

    @Override
    public boolean supportsConvert() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsConvert"));
    }

    @Override
    public boolean supportsCoreSQLGrammar() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCoreSQLGrammar"));
    }

    @Override
    public boolean supportsCorrelatedSubqueries() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsCorrelatedSubqueries"));
    }

    @Override
    public boolean supportsDataDefinitionAndDataManipulationTransactions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsDataDefinitionAndDataManipulationTransactions"));
    }

    @Override
    public boolean supportsDataManipulationTransactionsOnly() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsDataManipulationTransactionsOnly"));
    }

    @Override
    public boolean supportsDifferentTableCorrelationNames() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsDifferentTableCorrelationNames"));
    }

    @Override
    public boolean supportsExpressionsInOrderBy() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsExpressionsInOrderBy"));
    }

    @Override
    public boolean supportsExtendedSQLGrammar() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsExtendedSQLGrammar"));
    }

    @Override
    public boolean supportsFullOuterJoins() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsFullOuterJoins"));
    }

    @Override
    public boolean supportsGetGeneratedKeys() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsGetGeneratedKeys"));
    }

    @Override
    public boolean supportsGroupBy() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsGroupBy"));
    }

    @Override
    public boolean supportsGroupByBeyondSelect() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsGroupByBeyondSelect"));
    }

    @Override
    public boolean supportsGroupByUnrelated() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsGroupByUnrelated"));
    }

    @Override
    public boolean supportsIntegrityEnhancementFacility() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsIntegrityEnhancementFacility"));
    }

    @Override
    public boolean supportsLikeEscapeClause() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsLikeEscapeClause"));
    }

    @Override
    public boolean supportsLimitedOuterJoins() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsLimitedOuterJoins"));
    }

    @Override
    public boolean supportsMinimumSQLGrammar() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsMinimumSQLGrammar"));
    }

    @Override
    public boolean supportsMixedCaseIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsMixedCaseIdentifiers"));
    }

    @Override
    public boolean supportsMixedCaseQuotedIdentifiers() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsMixedCaseQuotedIdentifiers"));
    }

    @Override
    public boolean supportsMultipleOpenResults() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsMultipleOpenResults"));
    }

    @Override
    public boolean supportsMultipleResultSets() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsMultipleResultSets"));
    }

    @Override
    public boolean supportsMultipleTransactions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsMultipleTransactions"));
    }

    @Override
    public boolean supportsNamedParameters() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsNamedParameters"));
    }

    @Override
    public boolean supportsNonNullableColumns() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsNonNullableColumns"));
    }

    @Override
    public boolean supportsOpenCursorsAcrossCommit() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsOpenCursorsAcrossCommit"));
    }

    @Override
    public boolean supportsOpenCursorsAcrossRollback() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsOpenCursorsAcrossRollback"));
    }

    @Override
    public boolean supportsOpenStatementsAcrossCommit() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsOpenStatementsAcrossCommit"));
    }

    @Override
    public boolean supportsOpenStatementsAcrossRollback() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsOpenStatementsAcrossRollback"));
    }

    @Override
    public boolean supportsOrderByUnrelated() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsOrderByUnrelated"));
    }

    @Override
    public boolean supportsOuterJoins() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsOuterJoins"));
    }

    @Override
    public boolean supportsPositionedDelete() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsPositionedDelete"));
    }

    @Override
    public boolean supportsPositionedUpdate() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsPositionedUpdate"));
    }

    @Override
    public boolean supportsRefCursors() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsRefCursors"));
    }

    @Override
    public boolean supportsSavepoints() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSavepoints"));
    }

    @Override
    public boolean supportsSchemasInDataManipulation() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSchemasInDataManipulation"));
    }

    @Override
    public boolean supportsSchemasInIndexDefinitions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSchemasInIndexDefinitions"));
    }

    @Override
    public boolean supportsSchemasInPrivilegeDefinitions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSchemasInPrivilegeDefinitions"));
    }

    @Override
    public boolean supportsSchemasInProcedureCalls() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSchemasInProcedureCalls"));
    }

    @Override
    public boolean supportsSchemasInTableDefinitions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSchemasInTableDefinitions"));
    }

    @Override
    public boolean supportsSelectForUpdate() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSelectForUpdate"));
    }

    @Override
    public boolean supportsSharding() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSharding"));
    }

    @Override
    public boolean supportsStatementPooling() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsStatementPooling"));
    }

    @Override
    public boolean supportsStoredFunctionsUsingCallSyntax() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsStoredFunctionsUsingCallSyntax"));
    }

    @Override
    public boolean supportsStoredProcedures() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsStoredProcedures"));
    }

    @Override
    public boolean supportsSubqueriesInComparisons() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSubqueriesInComparisons"));
    }

    @Override
    public boolean supportsSubqueriesInExists() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSubqueriesInExists"));
    }

    @Override
    public boolean supportsSubqueriesInIns() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSubqueriesInIns"));
    }

    @Override
    public boolean supportsSubqueriesInQuantifieds() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsSubqueriesInQuantifieds"));
    }

    @Override
    public boolean supportsTableCorrelationNames() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsTableCorrelationNames"));
    }

    @Override
    public boolean supportsTransactions() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsTransactions"));
    }

    @Override
    public boolean supportsUnion() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsUnion"));
    }

    @Override
    public boolean supportsUnionAll() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "supportsUnionAll"));
    }

    @Override
    public boolean usesLocalFilePerTable() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "usesLocalFilePerTable"));
    }

    @Override
    public boolean usesLocalFiles() throws SQLException {
        return Boolean.parseBoolean(recorded(this.recorded, "usesLocalFiles"));
    }

    /** The methods whose answers the probe records, in the order of the JDK's interface. */
    static final String[] METHODS = {
            "allProceduresAreCallable",
            "allTablesAreSelectable",
            "autoCommitFailureClosesAllResultSets",
            "dataDefinitionCausesTransactionCommit",
            "dataDefinitionIgnoredInTransactions",
            "doesMaxRowSizeIncludeBlobs",
            "generatedKeyAlwaysReturned",
            "getCatalogSeparator",
            "getCatalogTerm",
            "getDatabaseMajorVersion",
            "getDatabaseMinorVersion",
            "getDatabaseProductName",
            "getDatabaseProductVersion",
            "getDefaultTransactionIsolation",
            "getExtraNameCharacters",
            "getIdentifierQuoteString",
            "getJDBCMajorVersion",
            "getJDBCMinorVersion",
            "getMaxBinaryLiteralLength",
            "getMaxCatalogNameLength",
            "getMaxCharLiteralLength",
            "getMaxColumnNameLength",
            "getMaxColumnsInGroupBy",
            "getMaxColumnsInIndex",
            "getMaxColumnsInOrderBy",
            "getMaxColumnsInSelect",
            "getMaxColumnsInTable",
            "getMaxConnections",
            "getMaxCursorNameLength",
            "getMaxIndexLength",
            "getMaxLogicalLobSize",
            "getMaxProcedureNameLength",
            "getMaxRowSize",
            "getMaxSchemaNameLength",
            "getMaxStatementLength",
            "getMaxStatements",
            "getMaxTableNameLength",
            "getMaxTablesInSelect",
            "getMaxUserNameLength",
            "getNumericFunctions",
            "getProcedureTerm",
            "getResultSetHoldability",
            "getSQLKeywords",
            "getSQLStateType",
            "getSchemaTerm",
            "getSearchStringEscape",
            "getStringFunctions",
            "getSystemFunctions",
            "getTimeDateFunctions",
            "isCatalogAtStart",
            "locatorsUpdateCopy",
            "nullPlusNonNullIsNull",
            "nullsAreSortedAtEnd",
            "nullsAreSortedAtStart",
            "nullsAreSortedHigh",
            "nullsAreSortedLow",
            "storesLowerCaseIdentifiers",
            "storesLowerCaseQuotedIdentifiers",
            "storesMixedCaseIdentifiers",
            "storesMixedCaseQuotedIdentifiers",
            "storesUpperCaseIdentifiers",
            "storesUpperCaseQuotedIdentifiers",
            "supportsANSI92EntryLevelSQL",
            "supportsANSI92FullSQL",
            "supportsANSI92IntermediateSQL",
            "supportsAlterTableWithAddColumn",
            "supportsAlterTableWithDropColumn",
            "supportsBatchUpdates",
            "supportsCatalogsInDataManipulation",
            "supportsCatalogsInIndexDefinitions",
            "supportsCatalogsInPrivilegeDefinitions",
            "supportsCatalogsInProcedureCalls",
            "supportsCatalogsInTableDefinitions",
            "supportsColumnAliasing",
            "supportsConvert",
            "supportsCoreSQLGrammar",
            "supportsCorrelatedSubqueries",
            "supportsDataDefinitionAndDataManipulationTransactions",
            "supportsDataManipulationTransactionsOnly",
            "supportsDifferentTableCorrelationNames",
            "supportsExpressionsInOrderBy",
            "supportsExtendedSQLGrammar",
            "supportsFullOuterJoins",
            "supportsGetGeneratedKeys",
            "supportsGroupBy",
            "supportsGroupByBeyondSelect",
            "supportsGroupByUnrelated",
            "supportsIntegrityEnhancementFacility",
            "supportsLikeEscapeClause",
            "supportsLimitedOuterJoins",
            "supportsMinimumSQLGrammar",
            "supportsMixedCaseIdentifiers",
            "supportsMixedCaseQuotedIdentifiers",
            "supportsMultipleOpenResults",
            "supportsMultipleResultSets",
            "supportsMultipleTransactions",
            "supportsNamedParameters",
            "supportsNonNullableColumns",
            "supportsOpenCursorsAcrossCommit",
            "supportsOpenCursorsAcrossRollback",
            "supportsOpenStatementsAcrossCommit",
            "supportsOpenStatementsAcrossRollback",
            "supportsOrderByUnrelated",
            "supportsOuterJoins",
            "supportsPositionedDelete",
            "supportsPositionedUpdate",
            "supportsRefCursors",
            "supportsSavepoints",
            "supportsSchemasInDataManipulation",
            "supportsSchemasInIndexDefinitions",
            "supportsSchemasInPrivilegeDefinitions",
            "supportsSchemasInProcedureCalls",
            "supportsSchemasInTableDefinitions",
            "supportsSelectForUpdate",
            "supportsSharding",
            "supportsStatementPooling",
            "supportsStoredFunctionsUsingCallSyntax",
            "supportsStoredProcedures",
            "supportsSubqueriesInComparisons",
            "supportsSubqueriesInExists",
            "supportsSubqueriesInIns",
            "supportsSubqueriesInQuantifieds",
            "supportsTableCorrelationNames",
            "supportsTransactions",
            "supportsUnion",
            "supportsUnionAll",
            "usesLocalFilePerTable",
            "usesLocalFiles" };
}
