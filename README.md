# Reactive Wayland Wallpaper: Native C++ Engine

![Interactive Dither Wallpaper Demo](dither_wallpaper_demo.gif)

A high-performance, battery-efficient, and visually fluid interactive wallpaper designed specifically for **Wayland compositors** (like **Hyprland**, Sway, etc.). 

This engine uses GTK3, GtkLayerShell, and Epoxy/OpenGL to map math equations directly to GPU fragment shaders, using ~290MB of RAM and achieving CPU usage near zero.

---

## Features
*   **Gaussian-Spline Physics:** Smooth peak density trailing for mouse cursor movements.
*   **Interactive Click Ripples:** Spawns radial waves on desktop click.
*   **Hardware Pixel-Locked Dithering:** Maps an 8x8 Bayer Matrix directly to physical screen coordinates (`gl_FragCoord.xy`) for a crisp, high-fidelity dithered aesthetic.
*   **Intelligent "Work-Mode" Throttling:** Detects open application windows via IPC. Throttles rendering to 20 fps, drops noise amplitude, and increases pixel scaling when working.
*   **DPMS Aware:** Freezes rendering automatically on screen sleep or screen lock (`hyprlock`).

---

## System Requirements & Dependencies

To compile and run this wallpaper engine, your system needs the following dependencies:

### 1. Compositor Requirement
*   A **Wayland compositor** supporting the Layer Shell protocol (e.g. **Hyprland**, Sway). *It will not run on X11.*

### 2. Build Dependencies (Arch Linux example)
Install the development libraries needed to compile the C++ source:
```bash
sudo pacman -S g++ pkg-config gtk3 gtk-layer-shell libepoxy
```

---

> [!IMPORTANT]
> **Wallpaper Daemons Conflict:** 
> Before starting the wallpaper engine, ensure you stop other desktop wallpaper managers (like `swww-daemon`, `hyprpaper`, or `mpvpaper`) to prevent rendering conflicts on the `background` shell layer.

## Compilation & Installation

The easiest way to build and install the wallpaper engine is using the provided `Makefile`. This will compile the code and install global command-line utilities so they are automatically available in all shell environments (Zsh, Fish, Bash, etc.) without needing manual aliases.



### 1. Build and Install System-wide
Run the following commands inside the repository:
```bash
make
sudo make install
```

> [!IMPORTANT]
> **Wallpaper Daemons Conflict:** 
> Before starting the wallpaper engine, ensure you stop other desktop wallpaper managers (like `swww-daemon`, `hyprpaper`, or `mpvpaper`, etc.) to prevent rendering conflicts on the `background` shell layer.

This installs the binary and configures three global commands:
*   **`wall-start`**: Starts the interactive wallpaper in the background.
*   **`wall-stop`**: Safely stops the wallpaper process.
*   **`wall-restart`**: Restarts the wallpaper.

### 2. Manual Controls (Without Installing)
If you prefer not to install the utilities globally, you can compile and control the engine locally:
```bash
# Compile
g++ -O3 engine.cpp -o dither-wallpaper `pkg-config --cflags --libs gtk+-3.0 gtk-layer-shell-0 epoxy` -lm

# Control
./wallpaper.sh start
./wallpaper.sh stop
./wallpaper.sh restart
```

### 3. Autostart (Persistence)
Running `wall-start` will only launch the wallpaper for your current login session. To make the wallpaper start automatically on boot, add the startup command to your compositor or desktop environment configuration:

*   **Hyprland** (add to `hyprland.conf` or `hyprland.lua`):
    ```conf
    exec-once = wall-start
    ```
*   **Sway** (add to config):
    ```conf
    exec wall-start
    ```
