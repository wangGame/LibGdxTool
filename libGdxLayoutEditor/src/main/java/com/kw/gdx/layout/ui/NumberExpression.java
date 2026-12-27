package com.kw.gdx.layout.ui;

/** 属性框只接受数字和四则运算，按常规优先级计算。 */
final class NumberExpression {
    private final String input;
    private int at;

    private NumberExpression(String text) {
        input = text;
    }

    static float evaluate(String text) {
        if (text.length() > 256) throw new NumberFormatException();
        NumberExpression parser = new NumberExpression(text);
        float value = (float)parser.sum();
        parser.space();
        if (parser.at != text.length() || !Float.isFinite(value)) throw new NumberFormatException();
        return value;
    }

    private void space() {
        while (at < input.length() && Character.isWhitespace(input.charAt(at))) at++;
    }

    private boolean take(char c) {
        space();
        if (at >= input.length() || input.charAt(at) != c) return false;
        at++;
        return true;
    }

    private double sum() {
        double v = product();
        while (true) {
            if (take('+')) v += product();
            else if (take('-')) v -= product();
            else return v;
        }
    }

    private double product() {
        double v = factor();
        while (true) {
            if (take('*')) v *= factor();
            else if (take('/')) {
                double divisor = factor();
                if (divisor == 0) throw new NumberFormatException();
                v /= divisor;
            } else return v;
        }
    }

    private double factor() {
        if (take('-')) return -factor();
        if (take('+')) return factor();
        if (take('(')) {
            double v = sum();
            if (!take(')')) throw new NumberFormatException();
            return v;
        }
        int start = at;
        digits();
        if (at < input.length() && input.charAt(at) == '.') {
            at++;
            digits();
        }
        if (at < input.length() && "eE".indexOf(input.charAt(at)) >= 0) {
            at++;
            if (at < input.length() && "+-".indexOf(input.charAt(at)) >= 0) at++;
            digits();
        }
        double result = Double.parseDouble(input.substring(start, at));
        if (!Double.isFinite(result)) throw new NumberFormatException();
        return result;
    }

    private void digits() {
        while (at < input.length() && Character.isDigit(input.charAt(at))) at++;
    }
}
