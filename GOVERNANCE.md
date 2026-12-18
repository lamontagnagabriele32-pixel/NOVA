# Governance

## Project Governance Model

Nova follows a **benevolent dictator for now (BDFN)** model transitioning to a **meritocratic consensus** model as the project matures.

---

## Roles & Responsibilities

### Project Lead (BDFN)

**Current**: Gabriele Lamonaca (@lamontagnagabriele32-pixel)

**Responsibilities**:
- Final decision authority on architecture, releases, priorities
- Maintain project vision and direction
- Manage access controls (GitHub, domains, infrastructure)
- Mediate conflicts
- Appoint maintainers

### Maintainers

**Criteria**:
- Consistent high-quality contributions (code, docs, review)
- Deep understanding of at least one subsystem
- Demonstrated good judgment and collaboration
- Active for 3+ months

**Responsibilities**:
- Review and merge PRs in their areas
- Triage issues
- Mentor contributors
- Participate in design discussions
- On-call for critical issues (rotation)

**Current Maintainers**:
- *(To be appointed as project grows)*

### Contributors

Anyone who submits PRs, issues, documentation, translations, or helps in discussions.

**Rights**:
- Submit PRs and issues
- Participate in discussions
- Vote on proposals (advisory)
- Request maintainer review

### Community Members

Users, mod developers, players, and enthusiasts.

**Rights**:
- Use the software
- Report bugs
- Request features
- Participate in discussions
- Create mods and content

---

## Decision Making

### Types of Decisions

| Decision Type | Process | Authority |
|---------------|---------|-----------|
| **Strategic** (roadmap, governance, legal) | Discussion → Consensus → Project Lead | Project Lead |
| **Architectural** (API changes, module structure) | RFC → Review → Consensus | Maintainers + Project Lead |
| **Feature** (new functionality) | PR → Review → Merge | Maintainers |
| **Bug Fix** | PR → Review → Merge | Any Maintainer |
| **Documentation** | PR → Review → Merge | Any Maintainer |
| **Release** | Checklist → Tag → Deploy | Project Lead |

### RFC Process (Request for Comments)

For significant changes:

1. **Draft** — Create RFC in `docs/rfc/` or GitHub Discussion
2. **Discuss** — 14-day comment period
3. **Revise** — Incorporate feedback
4. **Decide** — Maintainers vote, Project Lead final
5. **Implement** — PR with `rfc-<number>` label

### Voting

- **Maintainers**: Binding vote
- **Contributors**: Advisory vote (thumbs up/down on Discussion)
- **Quorum**: 3 maintainers or 50% of active maintainers
- **Pass**: Simple majority of maintainers

---

## Code of Conduct Enforcement

See [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md).

**Enforcement Team**: Project Lead + 2 Maintainers (rotating)

**Process**:
1. Report → Enforcement Team
2. Investigate → Gather evidence
3. Decide → Apply guidelines
4. Communicate → To reporter and subject
5. Appeal → Project Lead (final)

---

## Conflict Resolution

1. **Direct** — Parties discuss privately
2. **Mediated** — Maintainer mediates
3. **Escalated** — Project Lead decides
4. **Appeal** — Not available for Project Lead decisions

---

## Intellectual Property

### Copyright

- Contributors retain copyright to their contributions
- Project Lead holds copyright to project as collective work
- All contributions licensed under project license (MIT)

### Contributor License Agreement (CLA)

**Implicit CLA**: By submitting a PR, you agree:
- Your contribution is original work
- You license it under MIT
- You have authority to submit it

**Explicit CLA** (for large contributions):
- Corporate contributors may need signed CLA
- Contact Project Lead

### Trademarks

- "Nova" and logo are trademarks of the Nova Project
- Use requires permission (contact Project Lead)
- Mods: "Built with Nova" badge permitted

---

## Infrastructure & Assets

### Owned by Project

- GitHub organization: `your-org/nova`
- Domain: `nova-project.org` (planned)
- Discord server (planned)
- Social media accounts (planned)
- CI/CD secrets (GitHub Actions)

### Access Control

| Resource | Access | Managed By |
|----------|--------|------------|
| GitHub Admin | Project Lead | Project Lead |
| GitHub Maintain | Maintainers | Project Lead |
| GitHub Triage | Contributors | Maintainers |
| npm/GitHub Packages | Project Lead | Project Lead |
| Domain/DNS | Project Lead | Project Lead |
| Server infrastructure | Project Lead | Project Lead |

---

## Financial Transparency

### Current Status

**No funding** — All work is volunteer.

### Future Policy (if funded)

- Open Collective or GitHub Sponsors
- Transparent budget published quarterly
- Funds used for: infrastructure, bounties, conferences, legal
- No salaries without community vote

---

## Succession Planning

### Project Lead Transition

1. **Voluntary** — Project Lead nominates successor, maintainers confirm
2. **Involuntary** — 2/3 maintainer vote + community consensus
3. **Emergency** — Designated deputy assumes role temporarily

### Maintainer Emeritus

- Inactive 6+ months → Emeritus status
- Can return with maintainer sponsorship
- Retains credit in CONTRIBUTORS.md

---

## Amendments

This governance document can be amended by:
- Project Lead decision, OR
- 2/3 maintainer vote + 14-day community comment period

**Amendment History**:
- 2024-11-17: Initial version

---

## Contact
- **Project lead** — use the contact route in [Support](SUPPORT.md).
- **Security** — see [private disclosure](SECURITY.md).
- **Governance Questions**: GitHub Discussions (governance label)
