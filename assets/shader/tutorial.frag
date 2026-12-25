#ifdef GL_ES
precision mediump float;
#endif

varying vec4 v_color;
varying vec2 v_texCoord0;

uniform sampler2D u_texture;
uniform vec2 u_offset;
uniform float u_scale;
uniform vec2 u_center;
uniform float u_radius;
uniform float u_spot;
uniform vec4 u_rect;
uniform float u_rect_hole;

void main() {
    float mask_alpha = texture2D(u_texture, v_texCoord0).a * v_color.a;

    vec2 p = (gl_FragCoord.xy - u_offset) / u_scale;

    float d = distance(p, u_center);
    float circle = 1.0 - smoothstep(u_radius * 0.87, u_radius, d);

    vec2 half_size = max(
        (u_rect.zw - u_rect.xy) * 0.5 - vec2(28.0),
        vec2(0.0)
    );

    vec2 q = abs(p - (u_rect.xy + u_rect.zw) * 0.5) - half_size;

    float rd = length(max(q, 0.0))
        + min(max(q.x, q.y), 0.0) - 28.0;

    float rect = (1.0 - smoothstep(-1.0, 1.0, rd)) * u_rect_hole;

    float hole = clamp(max(circle * u_spot, rect), 0.0, 1.0);

    gl_FragColor = vec4(
        0.0,
        0.0,
        0.0,
        mask_alpha * (1.0 - hole)
    );
}