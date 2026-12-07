# Context Map

```mermaid
flowchart LR
    composition["Composition<br/>(build time: schema, repositories, DDL)"]
    intake["Statement Intake"]
    access["Access"]
    operations["Operations"]
    replication["Replication"]
    spi[["Database SPI<br/>(shared kernel)"]]
    composition -- "SqlDialect" --> spi
    intake -- "WireProtocolServer, LoginForwarder" --> spi
    replication -- "NativeTransactionLogReader, canonical rows" --> spi
    access -- "GrantInspector" --> spi
    intake -- "admits logins (customer/supplier)" --> access
    operations -- "configuration events" --> replication
    composition -. "generates the gateway's own repositories (ADR-77)" .-> operations
    composition -. "generates the gateway's own repositories (ADR-77)" .-> replication
```

* **Shared kernel:** `ddc-database-spi` and `ddc-model`. Every context speaks to a database only through the SPI
  (ADR-56).
* **Composition is upstream of everything that stores state,** the gateway included: the gateway's aggregates are
  persisted by repositories the composer generates.
* **Intake is a customer of Access:** every session is admitted by Access before it is forwarded.
