const get = (id) => document.getElementById(id);
const program = get("program");
const position = get("position");
const instructions = get("instructions");
const status = get("status");
const play = get("play");
const notes = {
  matrix_addition: "Adds two 2×2 matrices element by element. The four result words appear in row order.",
  sorting_alg: "Sorts [5, 4, 2, 6, 3, 7, 1, 8] in place with selection sort.",
};

let trace;
let index = 0;
let timer;
let pendingLoad;
let activeLine;
const lines = new Map();

function describeWords(target, names, values, previous) {
  const entries = values.map((value, i) => {
    const entry = document.createElement("div");
    const name = document.createElement("dt");
    const data = document.createElement("dd");
    name.textContent = names[i];
    data.textContent = value;
    entry.classList.toggle("changed", previous !== undefined && previous[i] !== value);
    entry.append(name, data);
    return entry;
  });
  target.replaceChildren(...entries);
}

function hex(address) {
  return `0x${address.toString(16).padStart(3, "0")}`;
}

function render() {
  const last = trace ? trace.frames.length - 1 : 0;
  get("reset").disabled = get("back").disabled = index === 0;
  get("step").disabled = play.disabled = get("end").disabled = index === last;
  play.textContent = timer === undefined ? "Play" : "Pause";
  position.disabled = !trace;
  position.max = last;
  position.value = index;
  if (!trace) return;

  const frame = trace.frames[index];
  const previous = trace.frames[index - 1];
  const nextLine = lines.get(frame.pc);
  if (activeLine !== nextLine) {
    activeLine?.removeAttribute("aria-current");
    nextLine.setAttribute("aria-current", "step");
    const row = nextLine.getBoundingClientRect();
    const viewport = instructions.getBoundingClientRect();
    if (row.top < viewport.top || row.bottom > viewport.bottom) {
      instructions.scrollTop += row.top - viewport.top - instructions.clientHeight / 3;
    }
    activeLine = nextLine;
  }

  const state = index === last ? "Halted" : "PC";
  const detail = `${state} at ${hex(frame.pc)} · Step ${index + 1} of ${last + 1} · Tick ${frame.tick}`;
  position.setAttribute("aria-valuetext", detail);
  // Avoid announcing every intermediate frame during playback.
  status.setAttribute("aria-live", timer === undefined ? "polite" : "off");
  status.textContent = detail;
  const [overflow, sign, zero] = frame.flags;
  get("flags").textContent = `OF ${overflow} · SF ${sign} · ZF ${zero}`;

  describeWords(get("registers"), trace.registerNames.map((name) => `%${name}`), frame.registers, previous?.registers);
  const decimal = (value) => BigInt.asIntN(64, BigInt(`0x${value}`)).toString();
  const addresses = frame.memory.map((_, i) => hex(0x1f8 - i * 8));
  describeWords(get("memory"), addresses, frame.memory.map(decimal), previous?.memory.map(decimal));
}

function pause() {
  clearInterval(timer);
  timer = undefined;
}

function seek(newIndex) {
  pause();
  index = newIndex;
  render();
}

async function read(url, format, signal) {
  const response = await fetch(url, { signal });
  if (!response.ok) throw new Error(`Could not load ${url}`);
  return format === "json" ? response.json() : response.text();
}

async function loadProgram() {
  pendingLoad?.abort();
  const controller = new AbortController();
  pendingLoad = controller;
  const base = `demo/${program.value}`;
  get("program-note").textContent = notes[program.value];
  get("listing").href = `${base}.yo`;
  get("image").href = `${base}.mem`;

  trace = undefined;
  lines.clear();
  activeLine = undefined;
  instructions.replaceChildren();
  get("registers").replaceChildren();
  get("memory").replaceChildren();
  get("flags").textContent = "OF — · SF — · ZF —";
  status.setAttribute("aria-live", "polite");
  status.textContent = "Loading trace…";
  seek(0);

  try {
    const [recording, listing] = await Promise.all([
      read(`${base}.json`, "json", controller.signal),
      read(`${base}.yo`, "text", controller.signal),
    ]);
    if (controller.signal.aborted) return;
    for (const line of listing.split("\n")) {
      const match = /^\s*0x([\da-f]+):\s+[\da-f]+\s+\|\s*([^#]+)/i.exec(line);
      if (!match) continue;
      const address = parseInt(match[1], 16);
      const row = document.createElement("li");
      const label = document.createElement("span");
      label.textContent = hex(address);
      row.append(label, ` ${match[2].trim()}`);
      lines.set(address, row);
    }
    if (recording.frames.length === 0 || recording.frames.some((frame) => !lines.has(frame.pc))) {
      throw new Error("Trace does not match the instruction listing");
    }
    instructions.replaceChildren(...lines.values());
    trace = recording;
    render();
  } catch (error) {
    if (controller.signal.aborted) return;
    status.textContent = "The trace could not load. Reload the page or choose another program.";
    console.error(error);
  }
}

program.addEventListener("change", loadProgram);
position.addEventListener("input", () => seek(Number(position.value)));
get("step").addEventListener("click", () => seek(index + 1));
get("back").addEventListener("click", () => seek(index - 1));
get("reset").addEventListener("click", () => seek(0));
get("end").addEventListener("click", () => seek(trace.frames.length - 1));
play.addEventListener("click", () => {
  if (timer !== undefined) {
    pause();
  } else {
    timer = setInterval(() => {
      index++;
      if (index === trace.frames.length - 1) pause();
      render();
    }, 90);
  }
  render();
});
loadProgram();
