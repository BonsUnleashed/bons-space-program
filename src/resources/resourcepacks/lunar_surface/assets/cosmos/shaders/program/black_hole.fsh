#version 150

// Bons Space Program: Gaia BH-1 drawn as a real black hole. Cosmic Horizons
// 0.0.7.3's post effect (cosmos:shaders/program/black_hole.fsh; Bons Space Program 2.6.14 made it round) bent rays with
// a hand-tuned pull and painted a symmetric disc. Here:
//   - light follows Schwarzschild null geodesics: x'' = -1.5 h^2 x / r^5 (h = |x cross x'|, rs = 1), integrated with
//     velocity Verlet from 60 rs in; rays that never come that close get the weak-field bend 2 rs / b. The shadow
//     (2.6 rs across), the photon ring and the far side of the disc lensed over the top and under the bottom all come
//     out of the physics;
//   - a thin disc from the innermost stable orbit (3 rs) to 12 rs, hottest at its inner edge (T ~ r^-3/4: white-hot
//     there, deep orange outward), Keplerian orbits (half the speed of light at the inner edge) with relativistic
//     Doppler beaming and gravitational redshift (colour temperature x g, brightness ~ (T g)^2.3: the approaching side
//     blazes, the receding side glows a dim red); turbulent lanes sheared by the differential rotation (the inner edge
//     turns fastest). Every crossing of the disc adds its light, so the higher-order images form the thin rings at the
//     shadow's edge;
//   - the starry background behind it lensed from the screen, as Cosmic Horizons did (rays bent off the screen fold back);
//   - a soft clip that keeps the disc's hue as it brightens (its hottest parts still burn white). Cosmic Horizons' disc
//     colour (Color, blue for Gaia BH-1) is not used: the light is blackbody, shifted. Tuned offline with preview_bh.py.
// Uniforms, the pass setup (cosmos:shaders/post + program/black_hole.json) and the background fold are Cosmic Horizons'.

#define PI 3.141592653589793
#define RIN 3.0           // innermost stable circular orbit (rs)
#define ROUT 12.0         // the disc's outer edge (rs)
#define R0 60.0           // geodesics are integrated inside this sphere (rs)
#define DISC_K 3700.0     // temperature (K) at the inner edge before the Doppler and gravitational shifts
#define DISC_POW 2.3      // brightness ~ (T g)^DISC_POW
#define DISC_EXPOSURE 6.0 // at Cosmic Horizons' intensity 112 (Gaia BH-1); scales with its intensity

uniform float Fov;

uniform float _Size = 0.25;
uniform float _Speed;
uniform float Scale;
uniform float Intensity;
uniform float _Steps;

uniform mat4 InvProjMatrix;
uniform mat4 InvViewModleMatrix;
uniform mat4 RotationMatrix;
uniform mat4 FullMatN;
uniform mat4 FullMatP;

uniform vec3 CameraPosition;
uniform vec3 BlackholePosition;
uniform vec3 Color;

uniform vec2 Resolution = vec2(1920, 1080);

uniform float GameTime;
uniform float RenderDistance;

uniform sampler2D DiffuseSampler;
uniform sampler2D depth;

uniform vec2 OutSize;

in vec2 texCoord;
out vec4 fragColor;

vec3 projectAndDivide(mat4 projectionMatrix, vec3 position) {
    vec4 homogeneousPos = projectionMatrix * vec4(position, 1);
    return homogeneousPos.xyz / homogeneousPos.w;
}

vec3 screenToView(vec3 Position) {
    vec3 ndcPos = Position * 2.0 - 1.0;
    return projectAndDivide(InvProjMatrix, ndcPos);
}

// the screen is a rectangle: where a bent ray's direction leaves it, it folds back (Cosmic Horizons' background)
float cubeDist(vec2 p) { return max(abs(p.x), abs(p.y)); }

// 2.21.0: a ship in front of the hole is in the picture already in which the light behind the hole is looked up, and its lamps came out as bright scratches
// across the disc. Where a bent ray lands on something near, another piece of open sky stands in for what that hides; black where there is none.
bool openSky(vec2 p) {
    return length(screenToView(vec3(p, textureLod(depth, p, 0.0).r))) >= RenderDistance * 16.0;
}

vec2 skyBeside(vec2 uv) {
    vec2 m = uv - 0.5;
    // the same column first, then nearer to the middle, then mirrored: like that neighbours find their sky side by side
    vec2 q[10] = vec2[10](uv + vec2(0.0, 0.22), uv - vec2(0.0, 0.22), uv + vec2(0.0, 0.35), uv - vec2(0.0, 0.35), 0.5 + m * 0.75, 0.5 + m * 0.5, 0.5 + m * 0.3,
            vec2(uv.x, 1.0 - uv.y), 1.0 - uv, vec2(1.0 - uv.x, uv.y));
    for (int i = 0; i < 10; i++) {
        if (cubeDist(q[i] - 0.5) < 0.498 && openSky(q[i])) return q[i];
    }
    for (int i = 0; i < 20; i++) {
        vec2 p = vec2(0.1 + 0.2 * float(i % 5), 0.125 + 0.25 * float(i / 5));
        if (openSky(p)) return p;
    }
    return vec2(-1.0);
}

vec4 background(vec3 ray) {
    vec3 calcRay = mat3(FullMatN) * ray;
    calcRay = calcRay * mat3(RotationMatrix);
    calcRay = calcRay / calcRay.z;
    vec2 uv = calcRay.xy;
    float fovslope = tan(Fov / 360. * PI);
    uv = vec2((uv.x / fovslope) / (OutSize.x / OutSize.y), uv.y / fovslope);
    float uvcubedist = cubeDist(uv);
    if (uvcubedist > 1.) {
        uv = uv / (uvcubedist * uvcubedist * uvcubedist);
    }
    uv = fract(uv * 0.5 + vec2(0.5));
    if (!openSky(uv)) {
        uv = skyBeside(uv);
        if (uv.x < 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    }
    return textureLod(DiffuseSampler, uv, 0.0);
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), f.x), mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), f.x), f.y);
}

// a blackbody's colour (linear RGB, brightest channel 1) at temperature T in kelvin (Helland's fit, then to linear)
vec3 blackbody(float T) {
    float t = clamp(T, 1000.0, 40000.0) / 100.0;
    vec3 c;
    c.r = t <= 66.0 ? 1.0 : clamp(1.29293618606 * pow(t - 60.0, -0.1332047592), 0.0, 1.0);
    c.g = t <= 66.0 ? clamp(0.39008157876 * log(t) - 0.63184144378, 0.0, 1.0) : clamp(1.12989086089 * pow(t - 60.0, -0.0755148492), 0.0, 1.0);
    c.b = t >= 66.0 ? 1.0 : (t <= 19.0 ? 0.0 : clamp(0.54320678911 * log(t - 10.0) - 1.19625408914, 0.0, 1.0));
    return pow(c, vec3(2.2));
}

// the disc where a ray crosses it at xc (rs units, disc plane y = 0, radius r), the ray heading away from the camera
// along dir: rgb = light it sends back along the ray (linear), a = opacity
vec4 disc(vec3 xc, vec3 dir, float r) {
    float prof = pow(r / RIN, -0.75);                                                  // T / T(inner edge)
    float beta = sqrt(0.5 / max(r - 1.0, 0.5));                                        // circular orbit speed (c)
    vec3 u = normalize(vec3(-xc.z, 0.0, xc.x));                                        // its direction of motion
    float g = sqrt(1.0 - beta * beta) / (1.0 - beta * dot(u, -dir)) * sqrt(max(1.0 - 1.0 / r, 0.0));
    // turbulence: rings in log-radius and streaks in angle (integer harmonics: no seam), sheared by the rotation
    float lr = log(r);
    float a = atan(xc.z, xc.x) - GameTime * _Speed * 6.0 * pow(RIN / r, 1.5);
    float rings = vnoise(vec2(lr * 14.0, 0.5)) * 0.6 + vnoise(vec2(lr * 37.0, 3.5)) * 0.4;
    float sw = 0.5 + 0.5 * sin(3.0 * a + lr * 11.0 + 2.0 * sin(2.0 * a - lr * 7.0));
    float fil = 0.5 + 0.5 * sin(9.0 * a + lr * 41.0 + 1.5 * sin(5.0 * a + lr * 13.0));
    float dens = (0.12 + 0.88 * pow(rings, 1.6)) * (0.55 + 0.45 * sw) * (0.75 + 0.25 * fil);
    dens *= smoothstep(RIN, RIN * 1.12, r) * (1.0 - smoothstep(ROUT * 0.65, ROUT, r));
    vec3 c = blackbody(DISC_K * prof * g);
    float I = pow(prof * g, DISC_POW);                // beamed and redshifted
    return vec4(c * I, clamp(dens * 0.9, 0.0, 0.95));
}

// the soft clip: the brightest channel follows 1 - exp(-m) and the others keep their ratio (the disc stays orange as it
// brightens), blended 25 % with the per-channel clip (the hottest parts still burn white)
vec3 softClip(vec3 x) {
    float m = max(max(x.r, x.g), max(x.b, 1e-6));
    return 0.75 * x * ((1.0 - exp(-m)) / m) + 0.25 * (vec3(1.0) - exp(-x));
}

void main() {
    float viewDepth = texture(depth, texCoord).r;
    vec3 viewPos = screenToView(vec3(texCoord, viewDepth));
    vec3 viewPosScreen = screenToView(vec3(texCoord, 1.));
    vec3 PlayerViewPos = (InvViewModleMatrix * vec4(viewPosScreen, 1.)).xyz;
    float viewDistance = length(viewPos);
    vec3 screen = texture(DiffuseSampler, texCoord).rgb;

    // the photon's position relative to the hole and its direction, in the hole's frame (disc in y = 0), rs = 1
    vec3 ray = mat3(FullMatP) * normalize(PlayerViewPos);
    vec3 pos = mat3(FullMatP) * ((BlackholePosition - CameraPosition) / Scale);
    float rs = max(_Size, 1e-5);
    vec3 x = pos / rs;
    vec3 v = normalize(ray);
    vec3 v0 = v;

    vec3 acc = vec3(0.0);      // disc light gathered front to back (linear)
    float alpha = 0.0;
    bool captured = false;
    float tca = -dot(x, v);                         // the straight line's closest approach to the hole
    float b2 = max(dot(x, x) - tca * tca, 0.0);
    bool near = dot(x, x) <= R0 * R0;
    if (!near && tca > 0.0 && b2 < R0 * R0) {
        x += v * (tca - sqrt(R0 * R0 - b2));        // straight in to the integration sphere
        near = true;
    }
    if (near) {
        vec3 hv = cross(x, v);
        float h2 = dot(hv, hv);
        for (int i = 0; i < 400; i++) {
            float r = length(x);
            if (r < 1.0) { captured = true; break; }
            if (r > R0 + 2.0 && dot(x, v) > 0.0) break;
            float dl = clamp(0.06 * r, 0.015, 4.0);
            vec3 a0 = -1.5 * h2 * x / pow(r, 5.0);
            vec3 xn = x + v * dl + 0.5 * a0 * dl * dl;
            vec3 an = -1.5 * h2 * xn / pow(length(xn), 5.0);
            vec3 vn = v + 0.5 * (a0 + an) * dl;
            if (x.y * xn.y < 0.0) {
                float f = x.y / (x.y - xn.y);
                vec3 xc = mix(x, xn, f);
                float rc = length(xc.xz);
                if (rc > RIN && rc < ROUT) {
                    vec4 d = disc(xc, normalize(mix(v, vn, f)), rc);
                    acc += (1.0 - alpha) * d.rgb * d.a;
                    alpha += (1.0 - alpha) * d.a;
                    if (alpha > 0.99) break;
                }
            }
            x = xn;
            v = vn;
        }
    }
    vec3 dirOut = normalize(v);
    if (!near) {
        // never within 60 rs: the weak-field deflection 2 rs / b toward the hole
        float b = sqrt(max(b2, 1e-6));
        vec3 toward = -(x + v0 * tca) / b;
        dirOut = normalize(v0 + toward * tan(min(2.0 / b, 1.2)));
    }
    float bend = acos(clamp(dot(v0, dirOut), -1.0, 1.0));
    vec3 bg = captured ? vec3(0.0) : mix(screen, background(dirOut).rgb, smoothstep(0.002, 0.02, bend));

    // the disc's light, soft-clipped (this pass works on the finished, display-encoded frame)
    float k = DISC_EXPOSURE * clamp(Intensity / 112.0, 0.3, 2.3);
    vec3 discLin = softClip(acc * k);
    // 2.6.17: Cosmic Horizons' black_hole.json still declares Color and _Steps, which this shader does not use (blackbody
    // light, its own step size); the compiler dropped them and Minecraft warned "could not find uniform" once at load. A
    // branch on a uniform the compiler cannot prove false keeps both active; Cosmic Horizons never sends a negative step
    // count, and the term would be invisible anyway.
    if (_Steps < -1.0e30) discLin += Color * 1e-30;
    vec3 col = pow(pow(max(bg, vec3(0.0)), vec3(2.2)) * (1.0 - alpha) + discLin, vec3(1.0 / 2.2));

    // terrain or a ship in front of the hole stays (Cosmic Horizons' depth test)
    float blackholeDistance = distance(BlackholePosition, CameraPosition);
    vec3 finalColor;
    if (blackholeDistance < viewDistance) finalColor = col;
    else finalColor = viewDistance < RenderDistance * 16.0 ? screen : col;
    fragColor = vec4(finalColor, 1.0);
}
