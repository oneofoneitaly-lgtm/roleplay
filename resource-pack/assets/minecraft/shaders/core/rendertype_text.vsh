#version 330

// Shader del testo di Minecraft 1.21.11 con una sola aggiunta: la HUD di Scirocca.

#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV2;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec2 texCoord0;

const vec3 SCIROCCA_TINTS[11] = vec3[11](
    vec3(1.0000, 1.0000, 1.0000),
    vec3(0.6627, 0.6980, 0.7686),
    vec3(0.3843, 0.8706, 0.5255),
    vec3(1.0000, 0.3608, 0.3725),
    vec3(1.0000, 0.6039, 0.2706),
    vec3(1.0000, 0.8235, 0.2471),
    vec3(0.2431, 0.8118, 0.4196),
    vec3(0.2471, 0.7569, 1.0000),
    vec3(0.7529, 0.5176, 0.9882),
    vec3(0.9137, 0.9255, 0.9373),
    vec3(0.5490, 0.5765, 0.6392)
);

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vec4 color = Color;

    ivec3 code = ivec3(round(Color.rgb * 255.0));
    if (ProjMat[2][3] == 0.0) {
        vec2 screen = abs(vec2(2.0 / ProjMat[0][0], 2.0 / ProjMat[1][1]));
        // Colori riservati: (254, 253, n) porta il testo al bordo destro, (254, 252, n)
        // in fondo allo schermo, (254, 251, n) lo lascia al centro in alto.
        // In tutti i casi la scritta prende la tinta n.
        if (code.r == 254 && (code.g == 253 || code.g == 252 || code.g == 251) && code.b < 11) {
            if (code.g == 253) {
                float centre = floor(ceil(screen.x - 0.001) / 2.0);
                gl_Position.x += (screen.x - centre) * ProjMat[0][0];
            } else if (code.g == 252) {
                gl_Position.y += (ceil(screen.y - 0.001) - 100.0) * ProjMat[1][1];
            }
            color.rgb = SCIROCCA_TINTS[code.b];
        } else if ((code == ivec3(128, 255, 32) || code == ivec3(0, 0, 0))
                && Position.y > screen.y - 40.0 && Position.y < screen.y - 22.0
                && abs(Position.x - screen.x * 0.5) < 24.0) {
            // Il numero del livello starebbe sopra la barra della vita.
            color.a = 0.0;
        }
    }

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = color * texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = UV0;
}
