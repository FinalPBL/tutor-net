# TutorNET Mobile App Architecture

## Architecture

The mobile application uses:

MVVM
+
Repository Pattern
+
Use Case / Domain boundary
+
feature-first package organization

## Runtime flow

UI
↓ user event
ViewModel
↓
UseCase
↓
Repository interface
↓
Repository implementation
↓
Remote / Local Data Source

State returns through:

Repository
↓
UseCase
↓
ViewModel
↓
StateFlow
↓
UI

## View

Compose/UI is responsible for:

- rendering state
- forwarding user events
- navigation triggers
- presentation-only behavior

UI MUST NOT:

- call Retrofit directly
- call Room directly
- contain repository logic
- contain business rules

## ViewModel

ViewModel is responsible for:

- UI state
- user-event orchestration
- calling use cases
- converting results into UI state

ViewModel MUST NOT:

- know Retrofit implementation
- know Room DAO implementation
- perform raw HTTP requests
- own persistence details
- contain reusable domain rules

## Domain

Domain contains:

- domain models
- use cases
- repository contracts

Domain MUST NOT depend on:

- Android UI
- Retrofit
- Room
- HTTP DTOs

## Data

Data contains:

- repository implementations
- remote data sources
- local data sources
- DTOs
- persistence models
- mapping

External models MUST be mapped before entering the domain layer.

## State

Prefer immutable UI state.

Example:

data class LoginUiState(
val email: String = "",
val loading: Boolean = false,
val error: String? = null
)

UI events flow toward ViewModel.

UI state flows from ViewModel toward UI.

Avoid mutable state shared directly between UI and repository.

## Backend Boundary

During app tasks:

services/**
gateway/**
spring-backend-microservice-template/**
infrastructure/**

are READ-ONLY.

If backend capability is missing:

BACKEND_CONTRACT_GAP