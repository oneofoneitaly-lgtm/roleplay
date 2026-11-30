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

    // Il colore riservato (254, 253, n) nell'interfaccia sposta il testo dal centro
    // dello schermo al bordo destro e lo colora con la tinta n.
    ivec3 code = ivec3(round(Color.rgb * 255.0));
    if (code.r == 254 && code.g == 253 && code.b < 11 && ProjMat[2][3] == 0.0) {
        float width = 2.0 / ProjMat[0][0];
        float centre = floor(ceil(width - 0.001) / 2.0);
        gl_Position.x += (width - centre) * ProjMat[0][0];
        color.rgb = SCIROCCA_TINTS[code.b];
    }

    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    vertexColor = color * texelFetch(Sampler2, UV2 / 16, 0);
    texCoord0 = UV0;
}
