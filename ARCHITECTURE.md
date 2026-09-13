# Summora architecture

Summora uses multi-module Clean Architecture with a strict inward dependency direction.

```text
app (Compose, navigation, Hilt composition root)
 ├── data (repository implementations and source coordination)
 └── domain (repository contracts and use cases)
      ├── core:model (pure business entities)
      └── core:common (typed results and errors)
```

`domain`, `core:model`, and `core:common` are pure Kotlin/JVM modules. They cannot import Android, Firebase, Room, Retrofit, or Compose. `data` is the only layer that will coordinate remote and local sources. `app` owns Android lifecycle, navigation, themes, and dependency assembly.

## Data flow

1. Compose sends an intent to a screen ViewModel.
2. The ViewModel invokes a focused domain use case.
3. The use case calls a repository contract.
4. The data implementation combines Firestore and Room and maps DTO/entity types into domain models.
5. The ViewModel maps domain models into immutable screen state.

Typed `AppResult` values cross repository boundaries so presentation code does not depend on transport-specific exceptions.

## Build baseline

- JDK 17
- Gradle 8.7
- Android Gradle Plugin 8.5.2
- Kotlin 1.9.0
- compile/target SDK 34, minimum SDK 27
- Compose BOM 2024.04.01

The versions are aligned with the local WhiskerBuds project. Core KTX uses its API-34-compatible 1.9.0 pin because the catalog's 1.15.0 entry requires compile SDK 35.

## Variant policy

Debug builds use `com.summora.app.debug`; release builds use `com.summora.app`. Release shrinking and resource optimization are enabled from the beginning so keep-rule issues surface before launch.
