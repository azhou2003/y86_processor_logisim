import com.cburch.logisim.circuit.Circuit;
import com.cburch.logisim.circuit.CircuitState;
import com.cburch.logisim.comp.ComponentDrawContext;
import com.cburch.logisim.data.Value;
import com.cburch.logisim.file.Loader;
import com.cburch.logisim.gui.hex.HexFile;
import com.cburch.logisim.instance.Instance;
import com.cburch.logisim.instance.StdAttr;
import com.cburch.logisim.proj.Project;
import com.cburch.logisim.std.memory.Counter;
import com.cburch.logisim.std.memory.MemContents;
import com.cburch.logisim.std.memory.Ram;
import com.cburch.logisim.std.memory.Rom;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;

/** Renders the circuit and records instruction-boundary snapshots in Logisim-evolution 3.8.0. */
class ExportDemo {
    private static final List<String> REGISTERS = List.of(
        "rax", "rcx", "rdx", "rbx", "rsp", "rbp", "rsi", "rdi",
        "r8", "r9", "r10", "r11", "r12", "r13", "r14"
    );
    private static final int TICK_LIMIT = 100_000;
    private static final Path OUTPUT = Path.of("site", "demo");

    public static void main(String[] args) {
        // Logisim starts simulator threads even when used without its GUI.
        try {
            export("matrix_addition", true, 183, 95, 24, 176);
            export("sorting_alg", false, 1, 2, 3, 4, 5, 6, 7, 8);
            System.exit(0);
        } catch (Exception error) {
            error.printStackTrace();
            System.exit(1);
        }
    }

    private static void export(String program, boolean renderCircuit, long... expected) throws Exception {
        var file = new Loader(null).openLogisimFile(new File("y86_processor.circ"));
        var rom = Rom.getMemContents(component(file.getCircuit("Fetch"), "Instruction_Memory"));
        if (!HexFile.open(rom, OUTPUT.resolve(program + ".mem").toFile())) {
            throw new IOException("Could not load ROM image for " + program);
        }

        var circuit = file.getMainCircuit();
        var state = new CircuitState(new Project(file), circuit);
        var pc = component(circuit, "Program_Counter").getPortLocation(Counter.OUT);
        var cycle = component(circuit, "Clock_Cycle").getPortLocation(Counter.OUT);
        var opcode = component(circuit, "icode").getLocation();
        var flags = component(circuit, "OF_SF_ZF").getLocation();
        var registers = REGISTERS.stream().map(name -> component(circuit, name).getLocation()).toList();
        var propagator = state.getPropagator();
        propagator.propagate();
        if (renderCircuit) {
            renderCircuit(state);
        }
        var ram = dataMemory(state);

        var frames = new ArrayList<String>();
        int instruction = 0;
        long previousCycle = -1;
        for (int tick = 0; tick < TICK_LIMIT; tick++) {
            long currentCycle = state.getValue(cycle).toLongValue();
            if (currentCycle == 0 && previousCycle != 0) {
                instruction = Math.toIntExact(state.getValue(pc).toLongValue());
                var values = new StringJoiner(",", "[", "]");
                for (var register : registers) {
                    values.add(quote(state.getValue(register).toHexString()));
                }
                var words = new StringJoiner(",", "[", "]");
                for (int i = 0; i < expected.length; i++) {
                    words.add(quote("%016x".formatted(readWord(ram, i))));
                }
                frames.add("""
                    {"pc":%d,"tick":%d,"flags":%s,"registers":%s,"memory":%s}""".formatted(
                    instruction, tick, quote(state.getValue(flags).toBinaryString()), values, words));
            }
            // The byte counter advances during Fetch. Use the saved instruction
            // address and confirm the decoded halt before finishing the trace.
            if (currentCycle == 1 && rom.get(instruction) == 0 && state.getValue(opcode).equals(Value.createKnown(4, 0))) {
                for (int i = 0; i < expected.length; i++) {
                    if (readWord(ram, i) != expected[i]) {
                        throw new IllegalStateException("Unexpected RAM output for " + program + " at word " + i);
                    }
                }
                var names = String.join(",", REGISTERS.stream().map(ExportDemo::quote).toList());
                Files.writeString(OUTPUT.resolve(program + ".json"),
                    "{\"registerNames\":[" + names + "],\"frames\":[\n" + String.join(",\n", frames) + "\n]}\n");
                System.out.printf("%s: %d snapshots; halted at 0x%03x%n", program, frames.size(), instruction);
                return;
            }
            previousCycle = currentCycle;
            propagator.toggleClocks();
            propagator.propagate();
            if (propagator.isOscillating()) {
                throw new IllegalStateException("Simulation oscillated while running " + program);
            }
        }
        throw new IllegalStateException(program + " did not halt within " + TICK_LIMIT + " ticks");
    }

    private static void renderCircuit(CircuitState state) throws IOException {
        var circuit = state.getCircuit();
        var bounds = circuit.getBounds().expand(28);
        var image = new BufferedImage(bounds.getWidth(), bounds.getHeight(), BufferedImage.TYPE_INT_RGB);
        var base = image.createGraphics();
        var drawing = (Graphics2D) base.create();
        try {
            base.setColor(Color.WHITE);
            base.fillRect(0, 0, image.getWidth(), image.getHeight());
            drawing.translate(-bounds.getX(), -bounds.getY());
            drawing.setColor(new Color(225, 231, 225));
            int gridX = Math.floorDiv(bounds.getX(), 10) * 10;
            int gridY = Math.floorDiv(bounds.getY(), 10) * 10;
            for (int x = gridX; x < bounds.getX() + bounds.getWidth(); x += 10) {
                for (int y = gridY; y < bounds.getY() + bounds.getHeight(); y += 10) {
                    drawing.fillRect(x, y, 1, 1);
                }
            }
            drawing.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            drawing.setColor(Color.BLACK);
            circuit.draw(new ComponentDrawContext(null, circuit, state, base, drawing), null);
        } finally {
            drawing.dispose();
            base.dispose();
        }
        ImageIO.write(image, "png", OUTPUT.resolve("circuit.png").toFile());
    }

    private static Instance component(Circuit circuit, String label) {
        return circuit.getNonWires().stream()
            .map(Instance::getInstanceFor)
            .filter(Objects::nonNull)
            .filter(instance -> label.equals(instance.getAttributeValue(StdAttr.LABEL)))
            .findFirst().orElseThrow(() -> new IllegalStateException("Missing circuit component: " + label));
    }

    private static MemContents dataMemory(CircuitState state) {
        var memory = state.getSubStates().stream()
            .filter(sub -> sub.getCircuit().getName().equals("Memory"))
            .findFirst().orElseThrow();
        var ram = memory.getCircuit().getNonWires().stream()
            .filter(comp -> comp.getFactory() instanceof Ram)
            .findFirst().orElseThrow();
        return ((Ram) ram.getFactory()).getContents(memory.getInstanceState(ram));
    }

    private static long readWord(MemContents ram, int index) {
        int address = 0x1f8 - index * 8;
        long value = 0;
        for (int offset = 0; offset < 8; offset++) {
            value |= ram.get(address + offset) << (8 * offset);
        }
        return value;
    }

    private static String quote(String value) {
        // Values are fixed register names or Logisim's formatted signal values.
        return "\"" + value + "\"";
    }
}
