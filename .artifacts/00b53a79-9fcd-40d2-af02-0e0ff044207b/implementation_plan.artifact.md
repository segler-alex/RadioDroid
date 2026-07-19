# Smooth Player Transition & Layout Fix - Phase 2

The goal is to eliminate the remaining UI "snapping" during player expansion and fix the overlapping issue where the player covers main content and part of the navigation bar.

## User Review Required

> [!IMPORTANT]
> I will change the transition logic from sudden visibility toggles (`GONE`/`VISIBLE`) to smooth alpha fading. This will significantly improve the visual quality of the transition but requires the main content to be always present in the layout (not removed).

## Proposed Changes

### [Layout & Visuals]

#### [MODIFY] [ActivityMain.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/ActivityMain.java)
- **Fix Overlap**: Set bottom padding on `containerView` programmatically in `onApplyWindowInsetsListener`. The padding will be equal to the player `peekHeight`.
- **Smooth Transition**:
    - In `onSlide(slideOffset)`:
        - Fade out `appBarLayout` as `slideOffset` increases: `appBarLayout.setAlpha(1 - slideOffset)`.
        - Fade out `containerView` as `slideOffset` increases: `containerView.setAlpha(1 - slideOffset)`.
        - Animate `BottomNavigationView` translation (already implemented, but ensure it's smooth).
    - In `onStateChanged`:
        - Only set `visibility` to `GONE` or `VISIBLE` at the *end* of the animation to ensure clicks don't go through to invisible views, but do it without causing a layout jump (using `INVISIBLE` might be safer).
- **Robust Peek Height**: Use `mBottomNavigationView.post()` to ensure we get the correct height after the view is laid out if it's 0 initially.

### [Player Fragments]

#### [MODIFY] [FragmentPlayerSmall.java](file:///C:/Users/user/Downloads/RadioDroid-main/RadioDroid-main/app/src/main/java/net/programmierecke/radiodroid2/FragmentPlayerSmall.java)
- (Optional) Ensure the small player view itself can be faded out if the full player is fading in, though usually the bottom sheet handles this by having one view on top of another.

## Verification Plan

### Automated Tests
- Build successful.

### Manual Verification
- **Smoothness**: Verify that sliding the player up/down is perfectly smooth with no snapping or "jumps".
- **Overlap**: Verify that the last items in the radio station list are fully visible and can be scrolled above the player "pill".
- **Interaction**: Verify that bottom navigation icons can still be clicked when the player is collapsed.
