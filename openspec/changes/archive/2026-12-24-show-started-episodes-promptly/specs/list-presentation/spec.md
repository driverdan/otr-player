# Spec Delta

## ADDED Requirements

### Requirement: Steady position in the Listening pane
When the contents of the Listening pane change while it is open, it SHALL stay at its top if the user has not scrolled down. If they have, the entries they are looking at SHALL stay in view.

#### Scenario: Section added at the top
- **WHEN** the pane is at its top and "Continue listening" is added above the other sections
- **THEN** its heading and first entry are visible without scrolling

#### Scenario: Scrolled down
- **WHEN** the user has scrolled down and "Continue listening" is added at the top
- **THEN** the entries they were looking at are still visible
