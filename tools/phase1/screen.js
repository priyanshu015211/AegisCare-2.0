(() => {
  'use strict';
  const { sections, version, empty, problems, parse, sample } = window.ClinicWorkbook;
  const get = selector => document.querySelector(selector);
  function element(tag, text, parent) {
    const node = document.createElement(tag);
    if (text) node.textContent = text;
    parent.append(node);
    return node;
  }
  let data = empty();
  let example = false;
  let dirty = false;
  let current = 0;
  const nav = sections.map((section, i) => {
    const button = element('button', '', get('nav'));
    element('b', '0' + (i + 1), button);
    element('span', section.title, button);
    element('small', '', button);
    button.onclick = () => show(i);
    return button;
  });
  get('form').onsubmit = event => event.preventDefault();
  const formatted = (n, unit) => n === null ? '—' : Number(n.toFixed(2)) + unit;
  const label = () => example ? 'Fictional example · Discard before review' : 'Working draft · Review only';

  function refresh(validate = false) {
    const pending = problems(data);
    const n = Object.keys(data).length;
    const count = n - Object.keys(pending).length;
    get('progress').max = n;
    get('progress').value = count;
    get('#status').textContent = count + ' of ' + n + ' recorded' + (dirty ? ' · Unsaved' : '');
    nav.forEach((button, i) => {
      const list = sections[i].fields;
      button.lastChild.textContent = list.filter(([key]) => !pending[key]).length + '/' + list.length;
      button.setAttribute('aria-current', current === i ? 'step' : 'false');
    });
    for (const [key] of sections[current].fields) {
      const error = pending[key] && (validate || data[key]) ? pending[key] : '';
      get('#error-' + key).textContent = error;
      get('#' + key).setAttribute('aria-invalid', error ? 'true' : 'false');
    }
    const m = window.ClinicMetrics.measure(data);
    get('#mean').textContent = formatted(m.mean, ' min');
    get('#callbacks').textContent = formatted(m.open, '');
    get('#rate').textContent = formatted(m.noShow, '%');
    get('#formula').textContent = 'Total booking minutes ÷ timed bookings. No-shows ÷ (attended + missed). Exclude cancellations and visits still pending. Eligible visits · ' + (m.eligible ?? '—');
    get('#pending').replaceChildren();
    if (current === sections.length - 1) {
      const gaps = Object.keys(pending).length;
      element('h3', gaps ? gaps + ' items to review' : 'Fields recorded · Verify the evidence with staff', get('#pending'));
      sections.forEach((section, i) => {
        const first = section.fields.find(([key]) => pending[key]);
        if (!first) return;
        const link = element('button', section.title + ' → ' + first[1], get('#pending'));
        link.onclick = () => { show(i); refresh(true); get('#' + first[0]).focus(); };
      });
    }
  }

  function show(index, focus = true) {
    current = index;
    const section = sections[index];
    get('h2').textContent = section.title;
    get('#intro').textContent = section.intro;
    get('#indicator').textContent = label();
    get('#indicator').className = 'overline' + (example ? ' sample' : '');
    get('#report').hidden = index !== sections.length - 1;
    get('#results').hidden = index < 3;
    get('#message').textContent = '';
    const form = get('form');
    form.replaceChildren();
    for (const [key, title, kind, cue] of section.fields) {
      const box = element('div', '', form);
      if (kind === 'notes' || kind === 'check') box.className = 'wide';
      const caption = element('label', title, box);
      caption.htmlFor = key;
      if (cue) element('p', cue, box).id = 'cue-' + key;
      const input = element(kind === 'notes' ? 'textarea' : 'input', '', box);
      input.id = key;
      input.maxLength = kind === 'notes' ? 600 : 150;
      if (kind === 'check') {
        input.type = 'checkbox';
        input.checked = data[key];
        caption.prepend(input);
        caption.className = 'check';
      } else {
        if (kind === 'date') input.type = 'date';
        if (kind === 'count' || kind === 'decimal') input.inputMode = kind === 'count' ? 'numeric' : 'decimal';
        input.value = data[key];
      }
      const error = element('small', '', box);
      error.id = 'error-' + key;
      input.setAttribute('aria-describedby', (cue ? 'cue-' + key + ' ' : '') + error.id);
      input.oninput = () => {
        data[key] = kind === 'check' ? input.checked : input.value;
        dirty = true;
        get('#message').textContent = '';
        refresh();
      };
    }
    get('#back').disabled = !index;
    get('#next').textContent = index === sections.length - 1 ? 'Check review' : 'Continue →';
    refresh();
    if (focus) { get('h2').focus({ preventScroll: true }); get('article').scrollIntoView({ block: 'start' }); }
  }

  get('#next').onclick = () => {
    if (current < sections.length - 1) return show(current + 1);
    refresh(true);
    get('#pending').scrollIntoView();
  };
  get('#back').onclick = () => show(current - 1);
  const replace = () => !dirty || confirm('Discard unsaved changes to this draft?');
  get('#clear').onclick = () => {
    if (!replace()) return;
    data = empty(); example = dirty = false; show(0);
  };
  get('#sample').onclick = () => {
    if (!replace()) return;
    data = sample(); example = true; dirty = false; show(3);
  };
  get('#save').onclick = () => {
    const file = new Blob([JSON.stringify({ version, example, data }, null, 2)], { type: 'application/json' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(file);
    link.download = 'AegisCare-' + (example ? 'example' : 'draft') + '.json';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 30000);
    dirty = false; refresh();
    get('#message').textContent = 'Download requested. Check your saved file before closing this page.';
  };
  get('#import-report').onclick = () => get('#build-file').click();
  get('#build-file').onchange = async event => {
    const file = event.target.files[0];
    event.target.value = '';
    if (!file) return;
    try {
      if (file.size > 100000) throw new Error();
      const result = window.buildEvidence(JSON.parse(await file.text()));
      if ((data.revision || data.schema) && !confirm('Replace the recorded revision and test results?')) return;
      Object.assign(data, result);
      dirty = true;
      show(sections.length - 1);
      get('#message').textContent = 'Build evidence imported. Clinic decisions remain separate.';
    } catch {
      alert('Choose a valid verification report. Your current draft is unchanged.');
    }
  };
  get('#load').onclick = () => get('#file').click();
  get('#file').onchange = async event => {
    const file = event.target.files[0];
    event.target.value = '';
    if (!file) return;
    try {
      if (file.size > 100000) throw new Error();
      const value = parse(await file.text());
      if (!replace()) return;
      data = value.data; example = value.example; dirty = false; show(0);
    } catch {
      alert('Choose a valid AegisCare Phase 1 draft under 100 KB. Your current work is unchanged.');
    }
  };
  window.addEventListener('beforeunload', event => {
    if (dirty) { event.preventDefault(); event.returnValue = true; }
  });

  function preparePrint() {
    const print = get('#paper');
    print.replaceChildren();
    element('h1', 'AegisCare · Routine visits', print);
    element('p', label() + ' · Clinical use remains on hold', print);
    element('p', 'Mean booking time · ' + get('#mean').textContent + '   /   Open callbacks · ' +
      get('#callbacks').textContent + '   /   No-show rate · ' + get('#rate').textContent, print);
    const errors = problems(data);
    for (const section of sections) {
      element('h2', section.title, print);
      for (const [key, title, kind] of section.fields) {
        const row = element('div', '', print);
        element('b', title, row);
        const value = kind === 'check' ? (data[key] ? 'Confirmed in draft' : '') : data[key];
        element('span', [value, errors[key]].filter(Boolean).join(' · '), row);
      }
    }
  }
  window.addEventListener('beforeprint', preparePrint);
  get('#print').onclick = () => { preparePrint(); window.print(); };
  show(0, false);
})();
