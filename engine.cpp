#include <gtk/gtk.h>
#include <gtk-layer-shell.h>
#include <epoxy/gl.h>
#include <math.h>
#include <time.h>
#include <string.h>
#include <ctype.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <dirent.h>
#include <malloc.h>

// --- Shaders ---
const char* VERTEX_SHADER = R"(
#version 330 core
layout(location = 0) in vec2 position;
out vec2 vUv;
void main() {
    vUv = position * 0.5 + 0.5;
    gl_Position = vec4(position, 0.0, 1.0);
}
)";

const char* FRAGMENT_SHADER = R"(
#version 330 core
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform vec2 resolution;
uniform float time;
uniform int enableMouseInteraction;
uniform vec4 mouseTrail[64];
uniform vec4 ripples[8];
uniform float waveAmplitude;
uniform float pixelSize;

const float bayerMatrix8x8[64] = float[64](
  0.0/64.0, 48.0/64.0, 12.0/64.0, 60.0/64.0,  3.0/64.0, 51.0/64.0, 15.0/64.0, 63.0/64.0,
  32.0/64.0,16.0/64.0, 44.0/64.0, 28.0/64.0, 35.0/64.0,19.0/64.0, 47.0/64.0, 31.0/64.0,
  8.0/64.0, 56.0/64.0,  4.0/64.0, 52.0/64.0, 11.0/64.0,59.0/64.0,  7.0/64.0, 55.0/64.0,
  40.0/64.0,24.0/64.0, 36.0/64.0, 20.0/64.0, 43.0/64.0,27.0/64.0, 39.0/64.0, 23.0/64.0,
  2.0/64.0, 50.0/64.0, 14.0/64.0, 62.0/64.0,  1.0/64.0,49.0/64.0, 13.0/64.0, 61.0/64.0,
  34.0/64.0,18.0/64.0, 46.0/64.0, 30.0/64.0, 33.0/64.0,17.0/64.0, 45.0/64.0, 29.0/64.0,
  10.0/64.0,58.0/64.0,  6.0/64.0, 54.0/64.0,  9.0/64.0,57.0/64.0,  5.0/64.0, 53.0/64.0,
  42.0/64.0,26.0/64.0, 38.0/64.0, 22.0/64.0, 41.0/64.0,25.0/64.0, 37.0/64.0, 21.0/64.0
);

vec4 mod289(vec4 x) { return x - floor(x * (1.0/289.0)) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }
vec2 fade(vec2 t) { return t*t*t*(t*(t*6.0-15.0)+10.0); }

float cnoise(vec2 P) {
  vec4 Pi = floor(P.xyxy) + vec4(0.0,0.0,1.0,1.0);
  vec4 Pf = fract(P.xyxy) - vec4(0.0,0.0,1.0,1.0);
  Pi = mod289(Pi);
  vec4 ix = Pi.xzxz; vec4 iy = Pi.yyww;
  vec4 fx = Pf.xzxz; vec4 fy = Pf.yyww;
  vec4 i = permute(permute(ix) + iy);
  vec4 gx = fract(i * (1.0/41.0)) * 2.0 - 1.0;
  vec4 gy = abs(gx) - 0.5;
  vec4 tx = floor(gx + 0.5);
  gx = gx - tx;
  vec2 g00 = vec2(gx.x, gy.x); vec2 g10 = vec2(gx.y, gy.y);
  vec2 g01 = vec2(gx.z, gy.z); vec2 g11 = vec2(gx.w, gy.w);
  vec4 norm = taylorInvSqrt(vec4(dot(g00,g00), dot(g01,g01), dot(g10,g10), dot(g11,g11)));
  g00 *= norm.x; g01 *= norm.y; g10 *= norm.z; g11 *= norm.w;
  float n00 = dot(g00, vec2(fx.x, fy.x)); float n10 = dot(g10, vec2(fx.y, fy.y));
  float n01 = dot(g01, vec2(fx.z, fy.z)); float n11 = dot(g11, vec2(fx.w, fy.w));
  vec2 fade_xy = fade(Pf.xy);
  vec2 n_x = mix(vec2(n00, n01), vec2(n10, n11), fade_xy.x);
  return 2.3 * mix(n_x.x, n_x.y, fade_xy.y);
}

float fbm(vec2 p) {
  float value = 0.0; float amp = 1.0; float freq = 3.0;
  for (int i = 0; i < 4; i++) {
    value += amp * abs(cnoise(p));
    p *= freq;
    amp *= waveAmplitude;
  }
  return value;
}

float pattern(vec2 p) {
  vec2 p2 = p - time * 0.05;
  return fbm(p + fbm(p2)); 
}

vec3 processFluid(vec2 fragCoord) {
  vec2 uv = fragCoord / resolution.xy;
  vec2 centeredUv = uv - 0.5;
  centeredUv.x *= resolution.x / resolution.y;
  vec2 totalVel = vec2(0.0);
  float totalWeight = 0.0;
  float peakWeight = 0.0;
  if (enableMouseInteraction == 1) {
      for(int i = 0; i < 63; i++) {
          vec4 trail1 = mouseTrail[i];
          vec4 trail2 = mouseTrail[i+1];
          if (trail1.x == 0.0 && trail1.y == 0.0) continue; 
          vec2 p1 = (trail1.xy / resolution.xy - 0.5) * vec2(1.0, -1.0);
          p1.x *= resolution.x / resolution.y;
          vec2 p2 = (trail2.xy / resolution.xy - 0.5) * vec2(1.0, -1.0);
          p2.x *= resolution.x / resolution.y;
          vec2 pa = centeredUv - p1, ba = p2 - p1;
          float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.000001), 0.0, 1.0);
          float d = length(pa - ba * h);
          float sigma = 0.035;
          float weight = exp(-(d * d) / (sigma * sigma));
          float age = mix(pow(1.0 - (float(i) / 63.0), 2.0), pow(1.0 - (float(i+1) / 63.0), 2.0), h);
          weight *= age;
          totalWeight += weight;
          peakWeight = max(peakWeight, weight);
          vec2 vel = mix(vec2(trail1.z, -trail1.w), vec2(trail2.z, -trail2.w), h) * 0.0002;
          totalVel += vel * weight;
      }
      
      for(int i = 0; i < 8; i++) {
          vec4 r = ripples[i];
          if (r.w > 0.0) {
              vec2 p = (r.xy / resolution.xy - 0.5) * vec2(1.0, -1.0);
              p.x *= resolution.x / resolution.y;
              vec2 dir = centeredUv - p;
              float dist = length(dir);
              if (dist < 0.0001) continue;
              dir = normalize(dir);
              
              float age = r.z;
              float radius = age * 0.4;
              float sigma = 0.04 + age * 0.02;
              float waveDist = abs(dist - radius);
              float weight = exp(-(waveDist * waveDist) / (sigma * sigma));
              float fade = pow(clamp(1.0 - (age / 2.0), 0.0, 1.0), 1.5);
              
              vec2 vel = dir * 0.06;
              totalWeight += weight * fade;
              peakWeight = max(peakWeight, weight * fade);
              totalVel += vel * weight * fade;
          }
      }
  }
  vec2 uvDisplacement = vec2(0.0);
  if (totalWeight > 0.001) {
      uvDisplacement = clamp((totalVel / totalWeight) * peakWeight, vec2(-0.12), vec2(0.12));
  }
  centeredUv -= uvDisplacement; 
  float f = pattern(centeredUv) + (pow(peakWeight, 4.0) * 0.12); 
  return mix(vec3(0.0), vec3(1.0), clamp(f, 0.0, 1.0));
}

vec3 dither(vec2 fragCoord, vec3 color) {
  ivec2 p = ivec2(fragCoord / pixelSize);
  int x = p.x % 8; int y = p.y % 8;
  float threshold = bayerMatrix8x8[y * 8 + x] - 0.25;
  color += vec3(threshold * (1.0 / 3.0));
  color = clamp(color - 0.2, 0.0, 1.0);
  return floor(color * 3.0 + 0.5) / 3.0;
}

void main() {
  vec2 fragCoord = gl_FragCoord.xy;
  vec2 uvPixel = pixelSize * floor(fragCoord / pixelSize);
  vec3 rgb = processFluid(uvPixel);
  fragColor = vec4(dither(fragCoord, rgb), 1.0);
}
)";

// --- Application State ---
struct TrailPoint { float x, y, vx, vy; };
#define MAX_TRAIL 64
TrailPoint trail[MAX_TRAIL];  // Fixed ring buffer — zero heap allocation
int trail_head = 0;
int trail_count = 0;

struct Ripple { float x, y, age; int active; };
#define MAX_RIPPLES 8
Ripple ripples[MAX_RIPPLES];
int ripple_idx = 0;

float current_mouse[2] = {0, 0}, last_mouse[2] = {0, 0}, target_mouse[2] = {0, 0}, smoothed_vel[2] = {0, 0};
int p_res[2] = {1920, 1080};
float p_scale = 1.0;
int has_windows = 0;
double start_time;
GLuint shader_program, vao;
int is_frozen = 0;

// Ring buffer helpers
static inline void trail_push(float x, float y, float vx, float vy) {
    trail_head = (trail_head - 1 + MAX_TRAIL) % MAX_TRAIL;
    trail[trail_head] = {x, y, vx, vy};
    if (trail_count < MAX_TRAIL) trail_count++;
}
static inline TrailPoint& trail_at(int i) {
    return trail[(trail_head + i) % MAX_TRAIL];
}

// --- Hyprland IPC (zero-fork, zero-heap) ---
static char ipc_sock_path[256] = {0};

static void init_ipc_path() {
    const char* xdg = getenv("XDG_RUNTIME_DIR");
    const char* sig = getenv("HYPRLAND_INSTANCE_SIGNATURE");
    if (xdg && sig)
        snprintf(ipc_sock_path, sizeof(ipc_sock_path), "%s/hypr/%s/.socket.sock", xdg, sig);
}

static int hyprland_ipc(const char* cmd, char* buf, int buf_size) {
    if (!ipc_sock_path[0]) return -1;
    int fd = socket(AF_UNIX, SOCK_STREAM, 0);
    if (fd < 0) return -1;
    struct sockaddr_un addr;
    memset(&addr, 0, sizeof(addr));
    addr.sun_family = AF_UNIX;
    strncpy(addr.sun_path, ipc_sock_path, sizeof(addr.sun_path) - 1);
    if (connect(fd, (struct sockaddr*)&addr, sizeof(addr)) < 0) { close(fd); return -1; }
    ssize_t wr = write(fd, cmd, strlen(cmd));
    (void)wr;
    int total = 0;
    ssize_t n;
    while ((n = read(fd, buf + total, buf_size - total - 1)) > 0) {
        total += (int)n;
        if (total >= buf_size - 1) break;
    }
    buf[total] = '\0';
    close(fd);
    return total;
}

static int is_hyprlock_running() {
    DIR* d = opendir("/proc");
    if (!d) return 0;
    struct dirent* ent;
    while ((ent = readdir(d))) {
        if (!isdigit(ent->d_name[0])) continue;
        char path[48];
        snprintf(path, sizeof(path), "/proc/%s/comm", ent->d_name);
        FILE* f = fopen(path, "r");
        if (!f) continue;
        char comm[16] = {0};
        if (fgets(comm, sizeof(comm), f)) {
            fclose(f);
            if (strncmp(comm, "hyprlock", 8) == 0) { closedir(d); return 1; }
        } else { fclose(f); }
    }
    closedir(d);
    return 0;
}

// --- Monitor Detection (GDK Native + Hyprland IPC) ---
void update_monitor_info(GtkWidget *win) {
    GdkWindow *gdk_win = gtk_widget_get_window(win);
    if (!gdk_win) return;
    GdkDisplay *display = gdk_window_get_display(gdk_win);
    GdkMonitor *monitor = gdk_display_get_monitor_at_window(display, gdk_win);
    if (!monitor) return;
    
    GdkRectangle geometry;
    gdk_monitor_get_geometry(monitor, &geometry);
    int scale = gdk_monitor_get_scale_factor(monitor);
    
    p_res[0] = geometry.width * scale;
    p_res[1] = geometry.height * scale;
    p_scale = (float)scale;

    // Check DPMS via IPC socket + /proc scan for hyprlock (no fork, no shell)
    static char mon_buf[4096];
    int dpms_off = 0;
    if (hyprland_ipc("j/monitors", mon_buf, sizeof(mon_buf)) > 0)
        dpms_off = (strstr(mon_buf, "\"dpmsStatus\": false") != NULL) ? 1 : 0;
    is_frozen = (is_hyprlock_running() || dpms_off) ? 1 : 0;
}

void update_window_count() {
    static char ws_buf[2048];
    if (hyprland_ipc("j/activeworkspace", ws_buf, sizeof(ws_buf)) <= 0) return;
    char* win_pos = strstr(ws_buf, "\"windows\":");
    if (win_pos) {
        char* p = win_pos + 10;
        while (*p && !isdigit(*p)) p++;
        if (isdigit(*p)) has_windows = (atoi(p) > 0) ? 1 : 0;
    }
}

// Cached uniforms
GLint u_resolution, u_time, u_enableMouse, u_waveAmplitude, u_pixelSize, u_mouseTrail, u_ripples;

gboolean environment_heartbeat(gpointer user_data) {
    update_window_count();
    update_monitor_info(GTK_WIDGET(user_data));
    malloc_trim(0); // Force glibc to return unused heap memory to OS
    return G_SOURCE_CONTINUE;
}

// --- Callbacks ---
gboolean on_render(GtkGLArea *area, GdkGLContext *context) {
    if (is_frozen) return TRUE;
    glViewport(0, 0, p_res[0], p_res[1]);
    glClearColor(0, 0, 0, 1);
    glClear(GL_COLOR_BUFFER_BIT);
    glUseProgram(shader_program);
    
    glUniform2f(u_resolution, (float)p_res[0], (float)p_res[1]);
    glUniform1f(u_time, (float)(g_get_monotonic_time() / 1000000.0 - start_time));
    glUniform1i(u_enableMouse, has_windows ? 0 : 1);
    glUniform1f(u_waveAmplitude, has_windows ? 0.03 : 0.12);
    glUniform1f(u_pixelSize, (has_windows ? 4.0f : 2.0f) * p_scale);
    
    static float trail_data[256];
    for(int i = 0; i < trail_count && i < MAX_TRAIL; i++) {
        TrailPoint& tp = trail_at(i);
        trail_data[i*4]   = tp.x;
        trail_data[i*4+1] = tp.y;
        trail_data[i*4+2] = tp.vx;
        trail_data[i*4+3] = tp.vy;
    }
    for(int i = trail_count; i < MAX_TRAIL; i++) {
        trail_data[i*4] = trail_data[i*4+1] = trail_data[i*4+2] = trail_data[i*4+3] = 0.0f;
    }
    glUniform4fv(u_mouseTrail, 64, trail_data);
    
    static float ripple_data[32];
    for(int i = 0; i < MAX_RIPPLES; i++) {
        ripple_data[i*4]   = ripples[i].active ? ripples[i].x : 0.0f;
        ripple_data[i*4+1] = ripples[i].active ? ripples[i].y : 0.0f;
        ripple_data[i*4+2] = ripples[i].age;
        ripple_data[i*4+3] = ripples[i].active ? 1.0f : 0.0f;
    }
    glUniform4fv(u_ripples, 8, ripple_data);
    
    glBindVertexArray(vao);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    return TRUE;
}

void on_realize(GtkGLArea *area) {
    gtk_gl_area_make_current(area);
    update_monitor_info(GTK_WIDGET(area));
    update_window_count(); // Check for apps instantly on startup
    
    GLuint vs = glCreateShader(GL_VERTEX_SHADER);
    glShaderSource(vs, 1, &VERTEX_SHADER, NULL);
    glCompileShader(vs);
    GLuint fs = glCreateShader(GL_FRAGMENT_SHADER);
    glShaderSource(fs, 1, &FRAGMENT_SHADER, NULL);
    glCompileShader(fs);
    shader_program = glCreateProgram();
    glAttachShader(shader_program, vs);
    glAttachShader(shader_program, fs);
    glLinkProgram(shader_program);
    glDetachShader(shader_program, vs);
    glDetachShader(shader_program, fs);
    glDeleteShader(vs);
    glDeleteShader(fs);
    
    u_resolution = glGetUniformLocation(shader_program, "resolution");
    u_time = glGetUniformLocation(shader_program, "time");
    u_enableMouse = glGetUniformLocation(shader_program, "enableMouseInteraction");
    u_waveAmplitude = glGetUniformLocation(shader_program, "waveAmplitude");
    u_pixelSize = glGetUniformLocation(shader_program, "pixelSize");
    u_mouseTrail = glGetUniformLocation(shader_program, "mouseTrail");
    u_ripples = glGetUniformLocation(shader_program, "ripples");
    
    float verts[] = {-1,-1, 1,-1, -1,1, 1,1};
    glGenVertexArrays(1, &vao);
    glBindVertexArray(vao);
    GLuint vbo; glGenBuffers(1, &vbo);
    glBindBuffer(GL_ARRAY_BUFFER, vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(verts), verts, GL_STATIC_DRAW);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 0, 0);
    glEnableVertexAttribArray(0);
}

gboolean on_tick(GtkWidget *widget, GdkFrameClock *frame_clock, gpointer user_data) {
    static int frame_count = 0;
    frame_count = (frame_count + 1) % 1000;
    
    if (is_frozen) return G_SOURCE_CONTINUE; // Full freeze on lock/sleep
    
    // Ripple aging runs at full rate so animations stay smooth even when throttled
    static double last_t = 0;
    double now = g_get_monotonic_time() / 1000000.0;
    float dt = (last_t == 0) ? 0.016 : (float)(now - last_t);
    last_t = now;
    
    for (int i = 0; i < MAX_RIPPLES; i++) {
        if (ripples[i].active) {
            ripples[i].age += dt;
            if (ripples[i].age > 2.0f) {
                ripples[i].active = 0;
            }
        }
    }
    
    // THROTTLING: Drop to ~20fps when apps are open to save GPU and Battery
    if (has_windows && (frame_count % 7 != 0)) {
        return G_SOURCE_CONTINUE;
    }
    
    if (!has_windows) {
        float lerp = fminf(dt * 24.0f, 1.0f);
        current_mouse[0] += (target_mouse[0] - current_mouse[0]) * lerp;
        current_mouse[1] += (target_mouse[1] - current_mouse[1]) * lerp;
        float vx = (current_mouse[0] - last_mouse[0]) / dt;
        float vy = (current_mouse[1] - last_mouse[1]) / dt;
        float v_lerp = fminf(dt * 16.0f, 1.0f);
        smoothed_vel[0] += (vx - smoothed_vel[0]) * v_lerp;
        smoothed_vel[1] += (vy - smoothed_vel[1]) * v_lerp;
        float spd = hypotf(smoothed_vel[0], smoothed_vel[1]);
        float sc = (spd > 8000.0f) ? 8000.0f / spd : 1.0f;
        trail_push(current_mouse[0], current_mouse[1], smoothed_vel[0]*sc, smoothed_vel[1]*sc);
        last_mouse[0] = current_mouse[0]; last_mouse[1] = current_mouse[1];
    } else {
        if (trail_count > 0 && trail_at(0).vx != 0) {
            trail_push(last_mouse[0], last_mouse[1], 0, 0);
        }
    }
    
    gtk_widget_queue_draw(widget);
    return G_SOURCE_CONTINUE;
}

gboolean on_mouse(GtkWidget *win, GdkEventMotion *event, gpointer data) {
    if (has_windows || is_frozen) return TRUE; // Disable interaction when apps are open or frozen
    target_mouse[0] = event->x * p_scale;
    target_mouse[1] = event->y * p_scale;
    return TRUE;
}

gboolean on_click(GtkWidget *win, GdkEventButton *event, gpointer data) {
    if (has_windows || is_frozen) return TRUE;
    ripples[ripple_idx].x = event->x * p_scale;
    ripples[ripple_idx].y = event->y * p_scale;
    ripples[ripple_idx].age = 0.0f;
    ripples[ripple_idx].active = 1;
    ripple_idx = (ripple_idx + 1) % MAX_RIPPLES;
    return TRUE;
}

int main(int argc, char *argv[]) {
    gtk_init(&argc, &argv);
    init_ipc_path();  // Cache the Hyprland IPC socket path once
    start_time = g_get_monotonic_time() / 1000000.0;
    
    GtkWidget *win = gtk_window_new(GTK_WINDOW_TOPLEVEL);
    gtk_layer_init_for_window(GTK_WINDOW(win));
    gtk_layer_set_layer(GTK_WINDOW(win), GTK_LAYER_SHELL_LAYER_BACKGROUND);
    gtk_layer_set_exclusive_zone(GTK_WINDOW(win), -1); // Don't be pushed by bars!
    gtk_layer_set_anchor(GTK_WINDOW(win), GTK_LAYER_SHELL_EDGE_TOP, TRUE);
    gtk_layer_set_anchor(GTK_WINDOW(win), GTK_LAYER_SHELL_EDGE_BOTTOM, TRUE);
    gtk_layer_set_anchor(GTK_WINDOW(win), GTK_LAYER_SHELL_EDGE_LEFT, TRUE);
    gtk_layer_set_anchor(GTK_WINDOW(win), GTK_LAYER_SHELL_EDGE_RIGHT, TRUE);
    
    GtkWidget *gl_area = gtk_gl_area_new();
    gtk_container_add(GTK_CONTAINER(win), gl_area);
    g_signal_connect(gl_area, "realize", G_CALLBACK(on_realize), NULL);
    g_signal_connect(gl_area, "render", G_CALLBACK(on_render), NULL);
    
    gtk_widget_add_events(win, GDK_POINTER_MOTION_MASK | GDK_BUTTON_PRESS_MASK);
    g_signal_connect(win, "motion-notify-event", G_CALLBACK(on_mouse), NULL);
    g_signal_connect(win, "button-press-event", G_CALLBACK(on_click), NULL);
    gtk_widget_add_tick_callback(win, on_tick, NULL, NULL);
    
    // Efficiently poll the system environment every 2 seconds instead of every frame
    g_timeout_add_seconds(2, environment_heartbeat, gl_area);
    
    gtk_widget_show_all(win);
    gtk_main();
    return 0;
}
