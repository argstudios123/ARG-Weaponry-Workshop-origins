package com.arg_studios.arg_weaponry.weapon.molang;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * A small, safe Molang evaluator: the expression language Blockbench writes into an animation keyframe's
 * {@code pre_effect_script}.
 *
 * <h2>What it is, and what it can never be</h2>
 * <p>{@code pre_effect_script} is text from a content pack. This class reads it as <em>arithmetic only</em> - numbers,
 * variables, operators and a handful of {@code math.*} functions - and never evaluates anything else. There is no
 * command, no function dispatch, no reflection, no I/O and no access to anything outside this object: an unknown
 * identifier, an unknown function or an unexpected character is a parse error, and a script that does not parse sets
 * nothing and reports why.</p>
 *
 * <h2>Supported Molang</h2>
 * <ul>
 *     <li>Statements separated by {@code ;}: {@code variable.<name> = <expression>}, with {@code +=}, {@code -=},
 *     {@code *=} and {@code /=} as well, and bare expressions (their value is discarded). {@code temp.<name>} is a
 *     scratch variable and is not returned.</li>
 *     <li>Numbers (integers and decimals), {@code + - * /}, unary {@code -} and {@code !}, parentheses.</li>
 *     <li>Comparisons {@code < <= > >= == !=}, logical {@code && ||}, and the ternary {@code a ? b : c}.</li>
 *     <li>Variables: {@code variable.x} (also written {@code v.x}); {@code temp.x}/{@code t.x} is scratch. An unassigned
 *     variable reads as {@code 0}.</li>
 *     <li>Queries: {@code query.anim_time} (also {@code q.anim_time}) is the keyframe's time in seconds; every other
 *     query reads as {@code 0}.</li>
 *     <li>Functions: {@code math.random(a, b)}, {@code math.min}, {@code math.max}, {@code math.clamp(x, lo, hi)},
 *     {@code math.abs}, {@code math.floor}, {@code math.ceil}, {@code math.round}, {@code math.sqrt},
 *     {@code math.sin}, {@code math.cos}, {@code math.mod(a, b)}, {@code math.lerp(a, b, t)} and the constant
 *     {@code math.pi}.</li>
 * </ul>
 *
 * <p>Evaluation is bounded: a script longer than {@value #MAX_LENGTH} characters, holding more than
 * {@value #MAX_STATEMENTS} statements or needing more than {@value #MAX_OPERATIONS} operations is refused rather than
 * run.</p>
 */
public final class MolangScript {

    /** The longest script text that is evaluated. */
    public static final int MAX_LENGTH = 2_048;

    /** The most statements one script may hold. */
    public static final int MAX_STATEMENTS = 256;

    /** The most operations one evaluation may perform. */
    public static final int MAX_OPERATIONS = 20_000;

    private MolangScript() {
    }

    /**
     * The outcome of evaluating a script.
     *
     * @param variables the {@code variable.*} values the script assigned, in assignment order; empty when it failed
     * @param error     why the script could not be evaluated, or {@code null} when it was
     */
    public record Result(Map<String, Double> variables, String error) {

        public Result {
            variables = variables == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(variables));
        }

        /** @return {@code true} when the script was evaluated. */
        public boolean isValid() {
            return error == null;
        }

        /**
         * @param name     the variable name without its {@code variable.} prefix
         * @param fallback the value to use when the script did not assign it
         * @return the assigned value, or {@code fallback}
         */
        public double number(String name, double fallback) {
            Double value = variables.get(name);
            return value == null || !Double.isFinite(value) ? fallback : value;
        }
    }

    /**
     * Evaluates a script with no animation time and a fixed random source.
     *
     * @param text the script, may be {@code null} or blank
     * @return the result; a blank script is valid and assigns nothing
     */
    public static Result evaluate(String text) {
        return evaluate(text, 0.0, () -> 0.0);
    }

    /**
     * Evaluates a script.
     *
     * @param text     the script as written in the keyframe, may be {@code null} or blank
     * @param animTime the value {@code query.anim_time} reports, in seconds
     * @param random   a source of random numbers in {@code [0, 1)} for {@code math.random}
     * @return the result; a blank script is valid and assigns nothing
     */
    public static Result evaluate(String text, double animTime, DoubleSupplier random) {
        if (text == null || text.isBlank()) {
            return new Result(Map.of(), null);
        }
        if (text.length() > MAX_LENGTH) {
            return new Result(Map.of(), "the script is longer than " + MAX_LENGTH + " characters");
        }
        try {
            Evaluator evaluator = new Evaluator(text, animTime, random == null ? () -> 0.0 : random);
            evaluator.run();
            return new Result(evaluator.variables, null);
        } catch (MolangError error) {
            return new Result(Map.of(), error.getMessage());
        }
    }

    /** Thrown internally for anything the evaluator refuses; never escapes {@link #evaluate}. */
    private static final class MolangError extends RuntimeException {

        private MolangError(String message) {
            super(message, null, false, false);
        }
    }

    /** One evaluation: the cursor over the text, the variables it has set and the work it is allowed to do. */
    private static final class Evaluator {

        private final String text;
        private final double animTime;
        private final DoubleSupplier random;
        private final Map<String, Double> variables = new LinkedHashMap<>();
        private final Map<String, Double> scratch = new LinkedHashMap<>();
        private int position;
        private int operations;

        private Evaluator(String text, double animTime, DoubleSupplier random) {
            this.text = text;
            this.animTime = animTime;
            this.random = random;
        }

        private void run() {
            int statements = 0;
            skipWhitespace();
            while (position < text.length()) {
                if (++statements > MAX_STATEMENTS) {
                    throw new MolangError("the script has more than " + MAX_STATEMENTS + " statements");
                }
                statement();
                skipWhitespace();
                if (position < text.length()) {
                    if (text.charAt(position) != ';') {
                        throw new MolangError("unexpected '" + text.charAt(position) + "' at position " + position);
                    }
                    position++;
                    skipWhitespace();
                }
            }
        }

        private void statement() {
            skipWhitespace();
            int start = position;
            String namespace = assignableNamespace();
            if (namespace != null) {
                String name = identifier();
                skipWhitespace();
                String operator = assignmentOperator();
                if (operator == null) {
                    // A bare variable reference is a valid (discarded) expression: read it as one.
                    position = start;
                    expression();
                    return;
                }
                double value = expression();
                double previous = namespace.equals("variable") ? variables.getOrDefault(name, 0.0)
                        : scratch.getOrDefault(name, 0.0);
                double result = switch (operator) {
                    case "=" -> value;
                    case "+=" -> previous + value;
                    case "-=" -> previous - value;
                    case "*=" -> previous * value;
                    case "/=" -> previous / value;
                    default -> throw new MolangError("the assignment '" + operator + "' is not supported");
                };
                (namespace.equals("variable") ? variables : scratch).put(name, result);
                return;
            }
            expression();
        }

        /** @return {@code variable}/{@code temp} for an assignable reference at the cursor, or {@code null} */
        private String assignableNamespace() {
            if (text.startsWith("variable.", position)) {
                position += "variable.".length();
                return "variable";
            }
            if (text.startsWith("temp.", position)) {
                position += "temp.".length();
                return "temp";
            }
            if (position + 1 < text.length() && text.charAt(position + 1) == '.') {
                char letter = text.charAt(position);
                if (letter == 'v') {
                    position += 2;
                    return "variable";
                }
                if (letter == 't') {
                    position += 2;
                    return "temp";
                }
            }
            return null;
        }

        private String assignmentOperator() {
            for (String candidate : new String[] {"+=", "-=", "*=", "/=", "="}) {
                if (text.startsWith(candidate, position)) {
                    position += candidate.length();
                    skipWhitespace();
                    return candidate;
                }
            }
            return null;
        }

        // --- expressions ---

        private double expression() {
            return ternary();
        }

        private double ternary() {
            double condition = logicalOr();
            skipWhitespace();
            if (position < text.length() && text.charAt(position) == '?') {
                position++;
                double whenTrue = expression();
                skipWhitespace();
                if (position >= text.length() || text.charAt(position) != ':') {
                    throw new MolangError("expected ':' in a ternary expression at position " + position);
                }
                position++;
                double whenFalse = expression();
                return condition != 0.0 ? whenTrue : whenFalse;
            }
            return condition;
        }

        private double logicalOr() {
            double value = logicalAnd();
            while (true) {
                skipWhitespace();
                if (!text.startsWith("||", position)) {
                    return value;
                }
                position += 2;
                double right = logicalAnd();
                value = value != 0.0 || right != 0.0 ? 1.0 : 0.0;
            }
        }

        private double logicalAnd() {
            double value = comparison();
            while (true) {
                skipWhitespace();
                if (!text.startsWith("&&", position)) {
                    return value;
                }
                position += 2;
                double right = comparison();
                value = value != 0.0 && right != 0.0 ? 1.0 : 0.0;
            }
        }

        private double comparison() {
            double value = additive();
            skipWhitespace();
            for (String candidate : new String[] {"<=", ">=", "==", "!=", "<", ">"}) {
                if (text.startsWith(candidate, position)) {
                    position += candidate.length();
                    double right = additive();
                    return switch (candidate) {
                        case "<=" -> value <= right ? 1.0 : 0.0;
                        case ">=" -> value >= right ? 1.0 : 0.0;
                        case "==" -> value == right ? 1.0 : 0.0;
                        case "!=" -> value != right ? 1.0 : 0.0;
                        case "<" -> value < right ? 1.0 : 0.0;
                        default -> value > right ? 1.0 : 0.0;
                    };
                }
            }
            return value;
        }

        private double additive() {
            double value = multiplicative();
            while (true) {
                skipWhitespace();
                if (position >= text.length()) {
                    return value;
                }
                char operator = text.charAt(position);
                if (operator != '+' && operator != '-') {
                    return value;
                }
                position++;
                double right = multiplicative();
                value = operator == '+' ? value + right : value - right;
                countOperation();
            }
        }

        private double multiplicative() {
            double value = unary();
            while (true) {
                skipWhitespace();
                if (position >= text.length()) {
                    return value;
                }
                char operator = text.charAt(position);
                if (operator != '*' && operator != '/') {
                    return value;
                }
                position++;
                double right = unary();
                value = operator == '*' ? value * right : value / right;
                countOperation();
            }
        }

        private double unary() {
            skipWhitespace();
            if (position < text.length()) {
                char operator = text.charAt(position);
                if (operator == '-') {
                    position++;
                    return -unary();
                }
                if (operator == '!') {
                    position++;
                    return unary() == 0.0 ? 1.0 : 0.0;
                }
                if (operator == '+') {
                    position++;
                    return unary();
                }
            }
            return primary();
        }

        private double primary() {
            skipWhitespace();
            countOperation();
            if (position >= text.length()) {
                throw new MolangError("the script ends in the middle of an expression");
            }
            char current = text.charAt(position);
            if (current == '(') {
                position++;
                double value = expression();
                skipWhitespace();
                if (position >= text.length() || text.charAt(position) != ')') {
                    throw new MolangError("expected ')' at position " + position);
                }
                position++;
                return value;
            }
            if (Character.isDigit(current) || current == '.') {
                return number();
            }
            return reference();
        }

        private double number() {
            int start = position;
            while (position < text.length()
                    && (Character.isDigit(text.charAt(position)) || text.charAt(position) == '.')) {
                position++;
            }
            String literal = text.substring(start, position);
            try {
                return Double.parseDouble(literal);
            } catch (NumberFormatException exception) {
                throw new MolangError("'" + literal + "' is not a number");
            }
        }

        private double reference() {
            if (text.startsWith("variable.", position) || text.startsWith("temp.", position)) {
                boolean scratchVariable = text.startsWith("temp.", position);
                position += scratchVariable ? "temp.".length() : "variable.".length();
                String name = identifier();
                return (scratchVariable ? scratch : variables).getOrDefault(name, 0.0);
            }
            if (text.startsWith("query.", position)) {
                position += "query.".length();
                return query(identifier());
            }
            if (text.startsWith("math.", position)) {
                position += "math.".length();
                return math(identifier());
            }
            if (position + 1 < text.length() && text.charAt(position + 1) == '.') {
                char letter = text.charAt(position);
                if (letter == 'v' || letter == 't' || letter == 'q' || letter == 'm') {
                    position += 2;
                    String name = identifier();
                    return switch (letter) {
                        case 'v' -> variables.getOrDefault(name, 0.0);
                        case 't' -> scratch.getOrDefault(name, 0.0);
                        case 'q' -> query(name);
                        default -> math(name);
                    };
                }
            }
            String word = identifier();
            return switch (word) {
                case "true" -> 1.0;
                case "false" -> 0.0;
                default -> throw new MolangError("'" + word + "' is not a value this engine evaluates");
            };
        }

        private double query(String name) {
            return name.equals("anim_time") ? animTime : 0.0;
        }

        private double math(String name) {
            if (name.equals("pi")) {
                return Math.PI;
            }
            skipWhitespace();
            if (position >= text.length() || text.charAt(position) != '(') {
                throw new MolangError("'math." + name + "' is not a value or a function this engine evaluates");
            }
            position++;
            java.util.List<Double> arguments = new java.util.ArrayList<>();
            skipWhitespace();
            if (position < text.length() && text.charAt(position) == ')') {
                position++;
            } else {
                while (true) {
                    arguments.add(expression());
                    skipWhitespace();
                    if (position >= text.length()) {
                        throw new MolangError("expected ')' after the arguments of 'math." + name + "'");
                    }
                    char next = text.charAt(position++);
                    if (next == ')') {
                        break;
                    }
                    if (next != ',') {
                        throw new MolangError("expected ',' or ')' in 'math." + name + "' at position " + position);
                    }
                }
            }
            return applyMath(name, arguments);
        }

        private double applyMath(String name, java.util.List<Double> arguments) {
            countOperation();
            switch (name) {
                case "random":
                    requireArguments(name, arguments, 2);
                    double low = arguments.get(0);
                    double high = arguments.get(1);
                    double sample = random.getAsDouble();
                    return low + (high - low) * Math.max(0.0, Math.min(1.0, sample));
                case "min":
                    requireArguments(name, arguments, 2);
                    return Math.min(arguments.get(0), arguments.get(1));
                case "max":
                    requireArguments(name, arguments, 2);
                    return Math.max(arguments.get(0), arguments.get(1));
                case "clamp":
                    requireArguments(name, arguments, 3);
                    double value = arguments.get(0);
                    double minimum = arguments.get(1);
                    double maximum = arguments.get(2);
                    return Math.max(Math.min(value, maximum), Math.min(minimum, maximum));
                case "abs":
                    requireArguments(name, arguments, 1);
                    return Math.abs(arguments.get(0));
                case "floor":
                    requireArguments(name, arguments, 1);
                    return Math.floor(arguments.get(0));
                case "ceil":
                    requireArguments(name, arguments, 1);
                    return Math.ceil(arguments.get(0));
                case "round":
                    requireArguments(name, arguments, 1);
                    return Math.round(arguments.get(0));
                case "sqrt":
                    requireArguments(name, arguments, 1);
                    return Math.sqrt(Math.max(0.0, arguments.get(0)));
                case "sin":
                    requireArguments(name, arguments, 1);
                    return Math.sin(arguments.get(0));
                case "cos":
                    requireArguments(name, arguments, 1);
                    return Math.cos(arguments.get(0));
                case "mod":
                    requireArguments(name, arguments, 2);
                    return arguments.get(1) == 0.0 ? 0.0 : arguments.get(0) % arguments.get(1);
                case "lerp":
                    requireArguments(name, arguments, 3);
                    double start = arguments.get(0);
                    double end = arguments.get(1);
                    return start + (end - start) * arguments.get(2);
                default:
                    throw new MolangError("'math." + name + "' is not a function this engine evaluates");
            }
        }

        private void requireArguments(String name, java.util.List<Double> arguments, int count) {
            if (arguments.size() != count) {
                throw new MolangError("'math." + name + "' takes " + count + " argument(s) but got "
                        + arguments.size());
            }
        }

        private String identifier() {
            skipWhitespace();
            int start = position;
            while (position < text.length()
                    && (Character.isLetterOrDigit(text.charAt(position)) || text.charAt(position) == '_')) {
                position++;
            }
            if (position == start) {
                throw new MolangError("expected a name at position " + position);
            }
            return text.substring(start, position);
        }

        private void skipWhitespace() {
            while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
                position++;
            }
        }

        private void countOperation() {
            if (++operations > MAX_OPERATIONS) {
                throw new MolangError("the script needs more than " + MAX_OPERATIONS + " operations");
            }
        }
    }
}
