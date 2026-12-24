# Feline Studio: requirements

Owner's words (24 Dec 2026): "seelen ui is way complicated for a normal user ... make it simple for the user to create,
customise and enhance the user experience by giving the tool to him while also maintain a proper rendering of the wallpaper".
Approved mockup: docs/mockups/studio.html.

1. One window, six tabs: Wallpaper, Cat, Colours & glass, Dock & top bar, Sounds, Animations. No jargon.
2. Live preview: the real animated wallpaper (the same HTML/CSS the shell renders) with the dock, top bar and cat drawn over it.
3. Wallpaper: pick the light-mode and the dark-mode wallpaper from the bundled ones, or use your own photo or video;
   light/dark follows Windows, or always light / always dark.
4. Animations: snowfall Off / Light / More (Christmas wallpapers).
5. Cat: breed, how many cats (1-5), size, follow the pointer, Pip the mouse, needs (food/play).
6. Colours & glass: glass strength slider.
7. Dock & top bar: icons grow when the pointer is over them (Muelle-style magnification) on/off.
8. Sounds: sounds on/off and a play button per sound.
9. One-click looks: Cozy night, Sunny, Minimal.
10. Nothing changes until Apply. Undo all goes back to how things were when the Studio opened.
11. Light on resources: the Studio's web view exists only while the window is open; the cat app stays under 60 MB when it's closed.
