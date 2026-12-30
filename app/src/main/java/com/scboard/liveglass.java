package com.scboard;

import android.annotation.TargetApi;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import java.util.HashMap;

@TargetApi(33)
final class LiveGlass {
    private static final String LENS = "uniform shader content;"
        + "uniform float4 head;"
        + "uniform float4 foot;"
        + "uniform float2 curve;"
        + "uniform float2 joint;"
        + "uniform float bevel;"
        + "uniform float push;"
        + "uniform float slack;"
        + "uniform float frost;"
        + "float depth(float2 p) {"
        + "  float u = clamp((p.y - joint.x) / max(joint.y - joint.x, 1.0), 0.0, 1.0);"
        + "  u = u * u * (3.0 - 2.0 * u);"
        + "  float l = mix(head.x, foot.x, u);"
        + "  float r = mix(head.z, foot.z, u);"
        + "  float mid = (head.y + foot.w) * 0.5;"
        + "  float k = p.y < mid ? curve.x : curve.y;"
        + "  float2 q = float2(abs(p.x - (l + r) * 0.5) - (r - l) * 0.5 + k, abs(p.y - mid) - (foot.w - head.y) * 0.5 + k);"
        + "  return k - length(max(q, float2(0.0))) - min(max(q.x, q.y), 0.0);"
        + "}"
        + "half4 main(float2 p) {"
        + "  float deep = depth(p);"
        + "  if (deep < -slack) return half4(0.0);"
        + "  float2 g = float2(depth(p + float2(2.0, 0.0)) - depth(p - float2(2.0, 0.0)), depth(p + float2(0.0, 2.0)) - depth(p - float2(0.0, 2.0)));"
        + "  float len = length(g);"
        + "  float2 away = len > 0.001 ? -g / len : float2(0.0);"
        + "  float t = clamp(deep / bevel, 0.0, 1.0);"
        + "  float edge = (1.0 - t) * (1.0 - t);"
        + "  float2 move = away * edge * push;"
        + "  half4 red = content.eval(p + move * 1.03);"
        + "  half4 green = content.eval(p + move);"
        + "  half4 blue = content.eval(p + move * 0.97);"
        + "  float4 seen = float4(red.r, green.g, blue.b, green.a);"
        + "  float a = frost + edge * 0.08;"
        + "  return half4(float4(a) + seen * (1.0 - a));"
        + "}";

    private static final class Pane {
        final RenderNode node = new RenderNode("pane");
        final RuntimeShader shader = new RuntimeShader(LENS);
    }

    private final RenderNode scene = new RenderNode("scene");
    private final HashMap<Object, Pane> panes = new HashMap<>();

    Canvas begin(int width, int height) {
        scene.setPosition(0, 0, width, height);
        return scene.beginRecording(width, height);
    }

    void end() {
        scene.endRecording();
    }

    boolean ready() {
        return scene.hasDisplayList();
    }

    void draw(Canvas c, Object who, RectF head, RectF foot, float top, float bottom, float neck, float d, float alpha, float frost) {
        Pane pane = panes.get(who);
        if (pane == null) panes.put(who, pane = new Pane());
        float room = d * 18f;
        int left = (int) Math.floor(Math.min(head.left, foot.left) - room);
        int up = (int) Math.floor(head.top - room);
        int right = (int) Math.ceil(Math.max(head.right, foot.right) + room);
        int down = (int) Math.ceil(foot.bottom + room);
        pane.node.setPosition(left, up, right, down);
        Canvas into = pane.node.beginRecording(right - left, down - up);
        into.translate(-left, -up);
        into.drawRenderNode(scene);
        pane.node.endRecording();
        RuntimeShader s = pane.shader;
        s.setFloatUniform("head", head.left - left, head.top - up, head.right - left, head.bottom - up);
        s.setFloatUniform("foot", foot.left - left, foot.top - up, foot.right - left, foot.bottom - up);
        s.setFloatUniform("curve", top, bottom);
        s.setFloatUniform("joint", head.bottom - top - up, neck - up);
        s.setFloatUniform("bevel", d * 9f);
        s.setFloatUniform("push", d * 14f);
        s.setFloatUniform("slack", d * 4f);
        s.setFloatUniform("frost", frost);
        pane.node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(s, "content"));
        pane.node.setAlpha(alpha);
        c.drawRenderNode(pane.node);
    }
}
