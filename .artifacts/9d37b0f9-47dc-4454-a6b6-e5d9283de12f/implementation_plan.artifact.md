# Architecture Modernization: MVVM Refactoring for AssistantOverlay

The current `AssistantOverlayActivity` manages all chat state, tools, and generative AI execution directly inside the Activity class using mutable properties (`var isGenerating by mutableStateOf(false)`, etc.). This is an anti-pattern in Android development for several reasons:
1. **Configuration Changes:** On foldable devices like the Z Flip7, folding or unfolding the screen can trigger an Activity recreation. State kept directly in the Activity (without `rememberSaveable` or a ViewModel) will be lost.
2. **Testability:** Business logic (talking to `AgentRunner`, handling tool confirmations) is tightly coupled to the Android UI lifecycle.
3. **Readability:** The activity is almost 400 lines long, mixing UI initialization, intent parsing, intent launching, permission handling, voice recording, and AI generation logic.

## Goal
Extract the state and business logic of `AssistantOverlayActivity` into a `AssistantOverlayViewModel`.

## Proposed Changes

### 1. Create `AssistantOverlayViewModel.kt`
Create a new ViewModel that holds the UI state for the Assistant Overlay.

#### [NEW] `AssistantOverlayViewModel.kt` (in `com.kairo.agent.ui.overlay`)
This ViewModel will expose a single `uiState` (via `StateFlow`) containing:
- `conversationHistory`
- `lastPrompt`, `responseText`, `isGenerating`, `statusMessage`
- `actionSummary`, `actionSuccess`
- `attachedImage`, `isScreenAttachment`
- `selectedPersona`, `miniMode`
- `nerdStats`
- `pendingToolConfirmation`

It will handle the business logic:
- `submitPrompt(...)`
- `stopGeneration()`
- `applyInitialExtras(...)`
- `handleMicClick(...)` (just the logic part, permission handling stays in Activity)

### 2. Refactor `AssistantOverlayActivity.kt`
Update the Activity to observe the ViewModel's state and pass UI events to it.

#### [MODIFY] `AssistantOverlayActivity.kt`
- Remove all `var ... by mutableStateOf(...)` fields.
- Instantiate the ViewModel using `viewModels<AssistantOverlayViewModel>()`.
- Collect the UI state in the `setContent` block using `viewModel.uiState.collectAsState()`.
- Pass events (like `onSend`, `onMicClick`, `onToggleMiniMode`) to the ViewModel.
- Keep only Android-specific concerns in the Activity (Permissions, ActivityResultLaunchers, Intents).

### 3. Update `AgentRunner` and `Engine` injections
Since the `ViewModel` will need to interact with `AgentRunner` and `GemmaAssistantEngine`, these should ideally be instantiated or injected into the ViewModel. We can use a simple ViewModelFactory for now to pass in the application context or repository instances.

## Verification Plan

### Manual Verification (Z Flip7)
- Deploy the app to the connected Z Flip7.
- Trigger the assistant overlay.
- Ask a prompt (e.g., "Hello").
- While the response is generating or after it finishes, **fold and unfold the device**.
- **Expected:** The chat history and current generation state should remain intact without resetting.

### Automated Tests
- Run `app:lintDebug` to ensure no new linting errors are introduced.
- Run unit tests to verify behavior.