#version 150

#moj_import <fog.glsl>

uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec3 cubeClip;

out vec4 fragColor;

void main() {
    // The layer of a face stops at the wedge of the face, where the layer of the next face goes on.
    if (max(abs(cubeClip.x), abs(cubeClip.z)) > cubeClip.y) {
        discard;
    }
    fragColor = linear_fog(vertexColor, vertexDistance, FogStart, FogEnd, FogColor);
}
