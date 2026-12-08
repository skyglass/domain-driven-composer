# Composition Entity Model

```mermaid
erDiagram
    DOMAINSCHEMA ||--o{ AGGREGATEDESCRIPTOR : describes
    DOMAINSCHEMA ||--o{ EVENTDESCRIPTOR : describes
    AGGREGATEDESCRIPTOR ||--|| FIELDDESCRIPTOR : "is identified by"
    AGGREGATEDESCRIPTOR ||--o{ FIELDDESCRIPTOR : has
    EVENTDESCRIPTOR ||--o{ FIELDDESCRIPTOR : has
    AGGREGATEDESCRIPTOR ||--o{ EVENTDESCRIPTOR : records
    DOMAINSCHEMA {
        string channels
    }
    AGGREGATEDESCRIPTOR {
        string name
    }
    EVENTDESCRIPTOR {
        string name
        int version
        string aggregate
        string channels
    }
    FIELDDESCRIPTOR {
        string name
        string type "a domain type, such as DECIMAL(12,2)"
    }
```

The domain schema compiler draws these relationships (`describe-aggregates-with-annotations-and-compile-a-domain-schema`);
an event descriptor names the aggregate that records it. Upcasts and the schema's version come with
`evolve-the-domain-model-without-breaking-older-clients`.
