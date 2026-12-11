package io.github.skyglass.ddc.jdbc;

/**
 * Every abstract method of {@code java.sql.DatabaseMetaData} that the driver does not offer, refused with
 * {@link Unsupported#feature}; generated from the JDK's interface, so no method stays undecided (ADR-153).
 */
interface UnsupportedDatabaseMetaDataMethods extends java.sql.DatabaseMetaData {
    @Override
    default boolean allProceduresAreCallable() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.allProceduresAreCallable");
    }

    @Override
    default boolean allTablesAreSelectable() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.allTablesAreSelectable");
    }

    @Override
    default boolean autoCommitFailureClosesAllResultSets() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.autoCommitFailureClosesAllResultSets");
    }

    @Override
    default boolean dataDefinitionCausesTransactionCommit() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.dataDefinitionCausesTransactionCommit");
    }

    @Override
    default boolean dataDefinitionIgnoredInTransactions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.dataDefinitionIgnoredInTransactions");
    }

    @Override
    default boolean deletesAreDetected(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.deletesAreDetected");
    }

    @Override
    default boolean doesMaxRowSizeIncludeBlobs() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.doesMaxRowSizeIncludeBlobs");
    }

    @Override
    default boolean generatedKeyAlwaysReturned() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.generatedKeyAlwaysReturned");
    }

    @Override
    default java.sql.ResultSet getAttributes(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getAttributes");
    }

    @Override
    default java.sql.ResultSet getBestRowIdentifier(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final int p3, final boolean p4) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getBestRowIdentifier");
    }

    @Override
    default java.lang.String getCatalogSeparator() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getCatalogSeparator");
    }

    @Override
    default java.lang.String getCatalogTerm() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getCatalogTerm");
    }

    @Override
    default java.sql.ResultSet getCatalogs() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getCatalogs");
    }

    @Override
    default java.sql.ResultSet getClientInfoProperties() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getClientInfoProperties");
    }

    @Override
    default java.sql.ResultSet getColumnPrivileges(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getColumnPrivileges");
    }

    @Override
    default java.sql.ResultSet getColumns(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getColumns");
    }

    @Override
    default java.sql.Connection getConnection() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getConnection");
    }

    @Override
    default java.sql.ResultSet getCrossReference(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3, final java.lang.String p4, final java.lang.String p5) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getCrossReference");
    }

    @Override
    default int getDatabaseMajorVersion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDatabaseMajorVersion");
    }

    @Override
    default int getDatabaseMinorVersion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDatabaseMinorVersion");
    }

    @Override
    default java.lang.String getDatabaseProductName() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDatabaseProductName");
    }

    @Override
    default java.lang.String getDatabaseProductVersion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDatabaseProductVersion");
    }

    @Override
    default int getDefaultTransactionIsolation() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDefaultTransactionIsolation");
    }

    @Override
    default int getDriverMajorVersion() {
        throw new UnsupportedOperationException(Unsupported.feature("DatabaseMetaData.getDriverMajorVersion").getMessage());
    }

    @Override
    default int getDriverMinorVersion() {
        throw new UnsupportedOperationException(Unsupported.feature("DatabaseMetaData.getDriverMinorVersion").getMessage());
    }

    @Override
    default java.lang.String getDriverName() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDriverName");
    }

    @Override
    default java.lang.String getDriverVersion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getDriverVersion");
    }

    @Override
    default java.sql.ResultSet getExportedKeys(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getExportedKeys");
    }

    @Override
    default java.lang.String getExtraNameCharacters() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getExtraNameCharacters");
    }

    @Override
    default java.sql.ResultSet getFunctionColumns(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getFunctionColumns");
    }

    @Override
    default java.sql.ResultSet getFunctions(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getFunctions");
    }

    @Override
    default java.lang.String getIdentifierQuoteString() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getIdentifierQuoteString");
    }

    @Override
    default java.sql.ResultSet getImportedKeys(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getImportedKeys");
    }

    @Override
    default java.sql.ResultSet getIndexInfo(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final boolean p3, final boolean p4) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getIndexInfo");
    }

    @Override
    default int getJDBCMajorVersion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getJDBCMajorVersion");
    }

    @Override
    default int getJDBCMinorVersion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getJDBCMinorVersion");
    }

    @Override
    default int getMaxBinaryLiteralLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxBinaryLiteralLength");
    }

    @Override
    default int getMaxCatalogNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxCatalogNameLength");
    }

    @Override
    default int getMaxCharLiteralLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxCharLiteralLength");
    }

    @Override
    default int getMaxColumnNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxColumnNameLength");
    }

    @Override
    default int getMaxColumnsInGroupBy() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxColumnsInGroupBy");
    }

    @Override
    default int getMaxColumnsInIndex() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxColumnsInIndex");
    }

    @Override
    default int getMaxColumnsInOrderBy() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxColumnsInOrderBy");
    }

    @Override
    default int getMaxColumnsInSelect() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxColumnsInSelect");
    }

    @Override
    default int getMaxColumnsInTable() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxColumnsInTable");
    }

    @Override
    default int getMaxConnections() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxConnections");
    }

    @Override
    default int getMaxCursorNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxCursorNameLength");
    }

    @Override
    default int getMaxIndexLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxIndexLength");
    }

    @Override
    default int getMaxProcedureNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxProcedureNameLength");
    }

    @Override
    default int getMaxRowSize() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxRowSize");
    }

    @Override
    default int getMaxSchemaNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxSchemaNameLength");
    }

    @Override
    default int getMaxStatementLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxStatementLength");
    }

    @Override
    default int getMaxStatements() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxStatements");
    }

    @Override
    default int getMaxTableNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxTableNameLength");
    }

    @Override
    default int getMaxTablesInSelect() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxTablesInSelect");
    }

    @Override
    default int getMaxUserNameLength() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getMaxUserNameLength");
    }

    @Override
    default java.lang.String getNumericFunctions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getNumericFunctions");
    }

    @Override
    default java.sql.ResultSet getPrimaryKeys(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getPrimaryKeys");
    }

    @Override
    default java.sql.ResultSet getProcedureColumns(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getProcedureColumns");
    }

    @Override
    default java.lang.String getProcedureTerm() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getProcedureTerm");
    }

    @Override
    default java.sql.ResultSet getProcedures(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getProcedures");
    }

    @Override
    default java.sql.ResultSet getPseudoColumns(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getPseudoColumns");
    }

    @Override
    default int getResultSetHoldability() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getResultSetHoldability");
    }

    @Override
    default java.sql.RowIdLifetime getRowIdLifetime() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getRowIdLifetime");
    }

    @Override
    default java.lang.String getSQLKeywords() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSQLKeywords");
    }

    @Override
    default int getSQLStateType() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSQLStateType");
    }

    @Override
    default java.lang.String getSchemaTerm() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSchemaTerm");
    }

    @Override
    default java.sql.ResultSet getSchemas() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSchemas");
    }

    @Override
    default java.sql.ResultSet getSchemas(final java.lang.String p0, final java.lang.String p1) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSchemas");
    }

    @Override
    default java.lang.String getSearchStringEscape() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSearchStringEscape");
    }

    @Override
    default java.lang.String getStringFunctions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getStringFunctions");
    }

    @Override
    default java.sql.ResultSet getSuperTables(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSuperTables");
    }

    @Override
    default java.sql.ResultSet getSuperTypes(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSuperTypes");
    }

    @Override
    default java.lang.String getSystemFunctions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getSystemFunctions");
    }

    @Override
    default java.sql.ResultSet getTablePrivileges(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getTablePrivileges");
    }

    @Override
    default java.sql.ResultSet getTableTypes() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getTableTypes");
    }

    @Override
    default java.sql.ResultSet getTables(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final java.lang.String[] p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getTables");
    }

    @Override
    default java.lang.String getTimeDateFunctions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getTimeDateFunctions");
    }

    @Override
    default java.sql.ResultSet getTypeInfo() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getTypeInfo");
    }

    @Override
    default java.sql.ResultSet getUDTs(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2, final int[] p3) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getUDTs");
    }

    @Override
    default java.lang.String getURL() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getURL");
    }

    @Override
    default java.lang.String getUserName() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getUserName");
    }

    @Override
    default java.sql.ResultSet getVersionColumns(final java.lang.String p0, final java.lang.String p1, final java.lang.String p2) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.getVersionColumns");
    }

    @Override
    default boolean insertsAreDetected(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.insertsAreDetected");
    }

    @Override
    default boolean isCatalogAtStart() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.isCatalogAtStart");
    }

    @Override
    default boolean isReadOnly() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.isReadOnly");
    }

    @Override
    default boolean isWrapperFor(final java.lang.Class<?> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.isWrapperFor");
    }

    @Override
    default boolean locatorsUpdateCopy() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.locatorsUpdateCopy");
    }

    @Override
    default boolean nullPlusNonNullIsNull() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.nullPlusNonNullIsNull");
    }

    @Override
    default boolean nullsAreSortedAtEnd() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.nullsAreSortedAtEnd");
    }

    @Override
    default boolean nullsAreSortedAtStart() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.nullsAreSortedAtStart");
    }

    @Override
    default boolean nullsAreSortedHigh() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.nullsAreSortedHigh");
    }

    @Override
    default boolean nullsAreSortedLow() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.nullsAreSortedLow");
    }

    @Override
    default boolean othersDeletesAreVisible(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.othersDeletesAreVisible");
    }

    @Override
    default boolean othersInsertsAreVisible(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.othersInsertsAreVisible");
    }

    @Override
    default boolean othersUpdatesAreVisible(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.othersUpdatesAreVisible");
    }

    @Override
    default boolean ownDeletesAreVisible(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.ownDeletesAreVisible");
    }

    @Override
    default boolean ownInsertsAreVisible(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.ownInsertsAreVisible");
    }

    @Override
    default boolean ownUpdatesAreVisible(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.ownUpdatesAreVisible");
    }

    @Override
    default boolean storesLowerCaseIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.storesLowerCaseIdentifiers");
    }

    @Override
    default boolean storesLowerCaseQuotedIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.storesLowerCaseQuotedIdentifiers");
    }

    @Override
    default boolean storesMixedCaseIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.storesMixedCaseIdentifiers");
    }

    @Override
    default boolean storesMixedCaseQuotedIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.storesMixedCaseQuotedIdentifiers");
    }

    @Override
    default boolean storesUpperCaseIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.storesUpperCaseIdentifiers");
    }

    @Override
    default boolean storesUpperCaseQuotedIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.storesUpperCaseQuotedIdentifiers");
    }

    @Override
    default boolean supportsANSI92EntryLevelSQL() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsANSI92EntryLevelSQL");
    }

    @Override
    default boolean supportsANSI92FullSQL() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsANSI92FullSQL");
    }

    @Override
    default boolean supportsANSI92IntermediateSQL() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsANSI92IntermediateSQL");
    }

    @Override
    default boolean supportsAlterTableWithAddColumn() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsAlterTableWithAddColumn");
    }

    @Override
    default boolean supportsAlterTableWithDropColumn() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsAlterTableWithDropColumn");
    }

    @Override
    default boolean supportsBatchUpdates() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsBatchUpdates");
    }

    @Override
    default boolean supportsCatalogsInDataManipulation() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCatalogsInDataManipulation");
    }

    @Override
    default boolean supportsCatalogsInIndexDefinitions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCatalogsInIndexDefinitions");
    }

    @Override
    default boolean supportsCatalogsInPrivilegeDefinitions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCatalogsInPrivilegeDefinitions");
    }

    @Override
    default boolean supportsCatalogsInProcedureCalls() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCatalogsInProcedureCalls");
    }

    @Override
    default boolean supportsCatalogsInTableDefinitions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCatalogsInTableDefinitions");
    }

    @Override
    default boolean supportsColumnAliasing() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsColumnAliasing");
    }

    @Override
    default boolean supportsConvert() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsConvert");
    }

    @Override
    default boolean supportsConvert(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsConvert");
    }

    @Override
    default boolean supportsCoreSQLGrammar() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCoreSQLGrammar");
    }

    @Override
    default boolean supportsCorrelatedSubqueries() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsCorrelatedSubqueries");
    }

    @Override
    default boolean supportsDataDefinitionAndDataManipulationTransactions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsDataDefinitionAndDataManipulationTransactions");
    }

    @Override
    default boolean supportsDataManipulationTransactionsOnly() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsDataManipulationTransactionsOnly");
    }

    @Override
    default boolean supportsDifferentTableCorrelationNames() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsDifferentTableCorrelationNames");
    }

    @Override
    default boolean supportsExpressionsInOrderBy() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsExpressionsInOrderBy");
    }

    @Override
    default boolean supportsExtendedSQLGrammar() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsExtendedSQLGrammar");
    }

    @Override
    default boolean supportsFullOuterJoins() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsFullOuterJoins");
    }

    @Override
    default boolean supportsGetGeneratedKeys() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsGetGeneratedKeys");
    }

    @Override
    default boolean supportsGroupBy() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsGroupBy");
    }

    @Override
    default boolean supportsGroupByBeyondSelect() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsGroupByBeyondSelect");
    }

    @Override
    default boolean supportsGroupByUnrelated() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsGroupByUnrelated");
    }

    @Override
    default boolean supportsIntegrityEnhancementFacility() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsIntegrityEnhancementFacility");
    }

    @Override
    default boolean supportsLikeEscapeClause() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsLikeEscapeClause");
    }

    @Override
    default boolean supportsLimitedOuterJoins() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsLimitedOuterJoins");
    }

    @Override
    default boolean supportsMinimumSQLGrammar() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsMinimumSQLGrammar");
    }

    @Override
    default boolean supportsMixedCaseIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsMixedCaseIdentifiers");
    }

    @Override
    default boolean supportsMixedCaseQuotedIdentifiers() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsMixedCaseQuotedIdentifiers");
    }

    @Override
    default boolean supportsMultipleOpenResults() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsMultipleOpenResults");
    }

    @Override
    default boolean supportsMultipleResultSets() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsMultipleResultSets");
    }

    @Override
    default boolean supportsMultipleTransactions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsMultipleTransactions");
    }

    @Override
    default boolean supportsNamedParameters() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsNamedParameters");
    }

    @Override
    default boolean supportsNonNullableColumns() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsNonNullableColumns");
    }

    @Override
    default boolean supportsOpenCursorsAcrossCommit() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsOpenCursorsAcrossCommit");
    }

    @Override
    default boolean supportsOpenCursorsAcrossRollback() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsOpenCursorsAcrossRollback");
    }

    @Override
    default boolean supportsOpenStatementsAcrossCommit() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsOpenStatementsAcrossCommit");
    }

    @Override
    default boolean supportsOpenStatementsAcrossRollback() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsOpenStatementsAcrossRollback");
    }

    @Override
    default boolean supportsOrderByUnrelated() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsOrderByUnrelated");
    }

    @Override
    default boolean supportsOuterJoins() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsOuterJoins");
    }

    @Override
    default boolean supportsPositionedDelete() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsPositionedDelete");
    }

    @Override
    default boolean supportsPositionedUpdate() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsPositionedUpdate");
    }

    @Override
    default boolean supportsResultSetConcurrency(final int p0, final int p1) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsResultSetConcurrency");
    }

    @Override
    default boolean supportsResultSetHoldability(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsResultSetHoldability");
    }

    @Override
    default boolean supportsResultSetType(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsResultSetType");
    }

    @Override
    default boolean supportsSavepoints() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSavepoints");
    }

    @Override
    default boolean supportsSchemasInDataManipulation() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSchemasInDataManipulation");
    }

    @Override
    default boolean supportsSchemasInIndexDefinitions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSchemasInIndexDefinitions");
    }

    @Override
    default boolean supportsSchemasInPrivilegeDefinitions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSchemasInPrivilegeDefinitions");
    }

    @Override
    default boolean supportsSchemasInProcedureCalls() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSchemasInProcedureCalls");
    }

    @Override
    default boolean supportsSchemasInTableDefinitions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSchemasInTableDefinitions");
    }

    @Override
    default boolean supportsSelectForUpdate() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSelectForUpdate");
    }

    @Override
    default boolean supportsStatementPooling() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsStatementPooling");
    }

    @Override
    default boolean supportsStoredFunctionsUsingCallSyntax() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsStoredFunctionsUsingCallSyntax");
    }

    @Override
    default boolean supportsStoredProcedures() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsStoredProcedures");
    }

    @Override
    default boolean supportsSubqueriesInComparisons() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSubqueriesInComparisons");
    }

    @Override
    default boolean supportsSubqueriesInExists() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSubqueriesInExists");
    }

    @Override
    default boolean supportsSubqueriesInIns() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSubqueriesInIns");
    }

    @Override
    default boolean supportsSubqueriesInQuantifieds() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsSubqueriesInQuantifieds");
    }

    @Override
    default boolean supportsTableCorrelationNames() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsTableCorrelationNames");
    }

    @Override
    default boolean supportsTransactionIsolationLevel(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsTransactionIsolationLevel");
    }

    @Override
    default boolean supportsTransactions() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsTransactions");
    }

    @Override
    default boolean supportsUnion() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsUnion");
    }

    @Override
    default boolean supportsUnionAll() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.supportsUnionAll");
    }

    @Override
    default <T> T unwrap(final java.lang.Class<T> p0) throws java.sql.SQLException {
        throw Unsupported.feature("Wrapper.unwrap");
    }

    @Override
    default boolean updatesAreDetected(final int p0) throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.updatesAreDetected");
    }

    @Override
    default boolean usesLocalFilePerTable() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.usesLocalFilePerTable");
    }

    @Override
    default boolean usesLocalFiles() throws java.sql.SQLException {
        throw Unsupported.feature("DatabaseMetaData.usesLocalFiles");
    }
}
