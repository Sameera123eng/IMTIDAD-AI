<div align="center">

<img src="Project_jdk25/src/images/IMTIDAD_logo.png" alt="IMTIDAD logo" width="140"/>

# IMTIDAD

### *Because the best student projects should not die after submission*

[![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![JavaFX](https://img.shields.io/badge/JavaFX-21.0.2-blue)](https://openjfx.io/)
[![Oracle](https://img.shields.io/badge/Oracle-XE-red?logo=oracle&logoColor=white)](https://www.oracle.com/database/technologies/xe-downloads.html)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![Shiraa 2026](https://img.shields.io/badge/Shiraa%202026-Project%20No.%20155-1f7a5c)](#)
[![AI](https://img.shields.io/badge/AI-Hybrid%20LLM%20%2B%20TF--IDF-purple)](#-ai-module)

**A smart university archive** that preserves the best student projects,
understands your search in Arabic, suggests the right project for you to
continue, and helps professors review it before publishing.

[About](#-about) · [Features](#-features) · [AI Module](#-ai-module) · [Getting Started](#-getting-started)

</div>

---

## 📌 About

Every year, excellent student projects are submitted — then disappear into
drawers and hard drives, and the next cohort starts from zero. **IMTIDAD**
breaks that cycle: a professor nominates an outstanding project, the student
documents it through a six-step wizard, the professor reviews and publishes
it, and another student can find it with Arabic semantic search and request
to **continue** it instead of starting over. Projects grow across years as
one lineage tree, not as repeated copies.

- **Team:** The Smart Loops — Shiraa 2026 (Arabic AI Hackathon), Society &
  Social Impact track, Project No. **155**
- **University:** University of Science and Technology — Aden

## ✨ Features

| Feature | Description |
|---|---|
| 🎓 **Reviewer-only nomination** | Only professors nominate outstanding projects; no random publishing |
| 🧭 **Six-step documentation wizard** | Type, details, team, technologies, links & attachments, preview |
| 🛂 **Project Passport** | One unified card: what works, what is missing, technologies, openness to continuation |
| 📋 **Review Queue** | Search & filters, checklist, notes, accept / request changes / reject |
| 🌳 **Lineage tree** | Every continuation creates an independent child project linked to the original — the original is never edited |
| 🔎 **Arabic semantic search** | Search in plain Arabic; results ranked by semantic similarity |
| 🌓 **Light & dark themes** | Full JavaFX interface with Arabic RTL support |
| 🔐 **Role-based access** | `STUDENT` · `REVIEWER` · `ADMIN` |

## 🔄 Workflow

```mermaid
flowchart LR
    A[🎓 Professor nominates] --> B[🧭 Student documents<br/>6 steps]
    B --> C[📝 Draft<br/>DRAFT]
    C --> D[📋 Review<br/>PENDING_REVIEW]
    D -->|Changes needed| E[↩️ NEEDS_CHANGES]
    E --> C
    D -->|Accepted| F[🌐 Published<br/>PUBLISHED]
    F --> G[🔎 Student finds it<br/>via smart search]
    G --> H[🌳 Continuation request]
    H -->|Accepted| I[🌱 New child project]
    I --> B
```

## 🤖 AI Module

A **hybrid** AI module: retrieval, ranking and duplicate detection are
classical and fully offline (Arabic text normalisation + TF-IDF +
cosine similarity + explicit rules), with an **optional LLM layer**
(`AiLlmClient`, OpenAI-compatible protocol, default Google Gemini
`gemini-2.5-flash`) that writes the passport's suggested improvements
and a reviewer note when an API key is configured. With no key or no
connection, everything falls back to the rules automatically — the app
works either way. Full details in [`AI_MODULE.md`](AI_MODULE.md).

1. **Semantic search + continuation recommender** (`AiSearchService`) —
   understands plain Arabic (normalising hamza forms, ta marbuta, and
   diacritics), ranks published projects by similarity, and suggests the
   best one to continue, including what it still lacks.
2. **Reviewer assistant** (`AiReviewAssistantService`) — a readiness score
   from 0–100 based on a weighted 9-item checklist, missing items,
   similarity warnings (threshold 0.45), and suggested notes. **It never
   decides** — the decision always belongs to the professor.
3. **Project Passport draft + duplicate detection**
   (`AiPassportService`) — an editable draft generated from the
   documentation by declared rules (suggested improvements written by
   the LLM when a key is configured); it lives on screen only and is
   never saved automatically.

> Design principle: AI suggests and assists; humans decide.

## 🛠️ Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 |
| UI | JavaFX 21.0.2 · FXML · CSS (8 screens, light/dark themes) |
| Database | Oracle XE · JDBC (`ojdbc11`) · 18 tables |
| Build | Maven |
| AI | Hybrid: Arabic normalisation + TF-IDF + cosine similarity (offline) + optional LLM (Gemini, OpenAI-compatible) with rules fallback |

## 🏗️ Architecture

```
Controller  →  Service  →  DAO  →  Oracle DB
   (FXML)     (business)    (SQL)   (18 tables)
```

```
Project_jdk25/
├── pom.xml
└── src/
    ├── com/imtidad/
    │   ├── Main.java
    │   ├── controller/    # FXML controllers
    │   ├── service/       # Business logic + AI services
    │   ├── dao/           # Database access
    │   ├── contract/      # Service interfaces
    │   ├── model/         # Entities
    │   └── util/          # Utilities (incl. Arabic text normalisation)
    ├── sql/               # Database schema
    └── config.properties.example
```

## 🚀 Getting Started

**Requirements:** JDK 21 · Maven · Oracle XE

```powershell
# 1) Start Oracle XE and create the schema from Project_jdk25/src/sql/imtidad_schema.sql
# 2) Copy config.properties.example to config.properties and set your connection details
cd Project_jdk25
mvn clean compile
mvn javafx:run
```

Or open `pom.xml` in IntelliJ IDEA as a Maven project and run
`com.imtidad.Main`. Detailed step-by-step instructions (Arabic):
[`RUN_INSTRUCTIONS_AR.md`](RUN_INSTRUCTIONS_AR.md).

> ⚠️ Never commit a real `config.properties` to GitHub — use the
> `ORACLE_URL` / `ORACLE_USER` / `ORACLE_PASSWORD` environment variables.

---

<div align="center">

**IMTIDAD** — because the best student projects should not die after submission 🌱

The Smart Loops · Shiraa 2026 · Project No. 155

</div>
