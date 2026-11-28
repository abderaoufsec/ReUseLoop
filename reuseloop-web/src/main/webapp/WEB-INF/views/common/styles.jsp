<style>
    :root { --ink:#172b3a; --muted:#587080; --brand:#087f5b; --brand-dark:#056548; --surface:#ffffff; --wash:#f3f8f5; --line:#d8e5dd; }
    * { box-sizing: border-box; }
    body { font-family: Inter, system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; margin: 0; min-height:100vh; color:var(--ink); background:var(--wash); line-height:1.55; }
    header { padding: .85rem max(1.25rem, calc((100vw - 1180px) / 2)); border-bottom: 1px solid var(--line); background:rgba(255,255,255,.96); position:sticky; top:0; z-index:10; }
    .navbar { max-width:1180px; margin:auto; display:flex; align-items:center; justify-content:space-between; gap:1rem; }
    .brand { font-weight:800; font-size:1.3rem; letter-spacing:-.04em; text-decoration: none; color:var(--brand); }
    .nav-links { display: flex; gap: .15rem; align-items: center; flex-wrap:wrap; justify-content:flex-end; }
    .nav-links a { text-decoration: none; color: var(--muted); padding: .4rem .65rem; border-radius: .5rem; font-size:.9rem; }
    .nav-links a:hover { color:var(--brand); background:#e8f5ef; }
    .btn-outline { border: 1px solid var(--brand); background: #fff; color:var(--brand); padding: .4rem .75rem; cursor: pointer; border-radius: .5rem; font-size: .9rem; font-weight:700; }
    .btn-outline:hover { background:#e8f5ef; }
    main { max-width: 1180px; margin: 0 auto; padding: 2.5rem 1.5rem; }
    h1 { margin: 0 0 .75rem; font-size: clamp(1.7rem, 3vw, 2.4rem); letter-spacing:-.04em; line-height:1.15; }
    h2 { letter-spacing:-.02em; } a { color:var(--brand); } button { font:inherit; }
    .auth-shell { min-height:100vh; display:grid; place-items:center; padding:1.5rem; background:radial-gradient(circle at top left,#d7f2e6,transparent 45%),var(--wash); }
    .auth-card { width:min(100%,460px); padding:2.25rem; background:var(--surface); border:1px solid var(--line); border-radius:1rem; box-shadow:0 18px 50px rgba(20,65,46,.10); }
    .auth-card input, .auth-card select { width:100%; }
    .hero { max-width:1180px; margin:0 auto; padding:clamp(4rem,10vw,8rem) 1.5rem; display:grid; grid-template-columns:1.25fr .75fr; gap:3rem; align-items:center; }
    .hero-copy { max-width:700px; } .eyebrow { color:var(--brand); font-size:.78rem; letter-spacing:.12em; font-weight:800; text-transform:uppercase; }
    .hero h1 { font-size:clamp(2.5rem,6vw,4.75rem); margin:.5rem 0 1rem; } .hero p { color:var(--muted); font-size:1.15rem; max-width:58ch; }
    .hero-panel { padding:1.75rem; border-radius:1rem; color:#eafff6; background:linear-gradient(145deg,#087f5b,#03563e); box-shadow:0 20px 40px rgba(5,101,72,.22); }
    .hero-actions { display:flex; flex-wrap:wrap; gap:.75rem; margin-top:1.5rem; }
    .toast { padding: 0.75rem 1rem; border-radius: 4px; margin-bottom: 1rem; font-size: 0.95rem; }
    .toast.success { background: #e7f7ec; border: 1px solid #2e9e63; color: #1b6b3b; }
    .toast.error { background: #fbeaea; border: 1px solid #c94a4a; color: #8b2a2a; }
    .toast.warn { background: #fff7e6; border: 1px solid #d9a400; color: #7a5a00; }
    .toolbar { display: flex; flex-wrap: wrap; gap: 0.75rem; align-items: flex-end; margin-bottom: 1.5rem; border-bottom: 1px solid #ddd; padding-bottom: 1rem; }
    .toolbar form { display: flex; flex-wrap: wrap; gap: 0.5rem; align-items: flex-end; }
    .toolbar input, .toolbar select { padding: 0.5rem 0.75rem; border: 1px solid #ccc; border-radius: 4px; font-size: 0.9rem; }
    .toolbar button, .auth-card button { padding: .55rem 1rem; border: 1px solid var(--brand); background: var(--brand); color: #fff; border-radius: .5rem; cursor: pointer; font-size: .9rem; font-weight:700; }
    .toolbar button.secondary { background: #fff; color: var(--brand); }
    .toolbar a.btn { padding: .55rem 1rem; border: 1px solid var(--brand); background: var(--brand); color: #fff; border-radius: .5rem; text-decoration: none; font-size: .9rem; font-weight:700; }
    .empty { text-align: center; padding: 3rem; color: #666; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 1.25rem; }
    .card { border: 1px solid var(--line); border-radius: .85rem; padding: 1.1rem; background: #fff; box-shadow:0 5px 16px rgba(20,65,46,.04); }
    .card img { width: 100%; height: 160px; object-fit: cover; border-radius: 6px; background: #f4f4f4; margin-bottom: 0.75rem; }
    .card h2 { margin: 0 0 0.5rem 0; font-size: 1.1rem; }
    .card h2 a { text-decoration: none; color: #222; }
    .card h2 a:hover { color: #0b5ed7; }
    .meta { font-size: 0.85rem; color: #555; margin-bottom: 0.5rem; }
    .meta span { display: inline-block; margin-right: 0.75rem; }
    .badge { display: inline-block; padding: 0.15rem 0.5rem; border-radius: 10px; font-size: 0.75rem; font-weight: 600; margin-right: 0.4rem; }
    .badge.available { background: #e7f7ec; color: #1b6b3b; }
    .badge.reserved { background: #e7f0fb; color: #1d5ba3; }
    .badge.claimed { background: #fbeaea; color: #8b2a2a; }
    .badge.withdrawn { background: #eaeaea; color: #777; }
    .badge.pending, .badge.warn { background: #fff7e6; color: #7a5a00; }
    .badge.approved, .badge.active { background: #e7f0fb; color: #1d5ba3; }
    .badge.rejected, .badge.cancelled, .badge.expired { background: #eaeaea; color: #666; }
    .badge.fulfilled { background: #e7f7ec; color: #1b6b3b; }
    .btn { display: inline-block; padding: .55rem 1rem; border: 1px solid var(--brand); background: var(--brand); color: #fff; border-radius: .5rem; text-decoration: none; cursor: pointer; font-size: .9rem; font-weight:700; }
    .btn:hover { opacity: 0.9; }
    .btn.secondary { background: #fff; color: #0b5ed7; }
    textarea { padding: 0.5rem; border: 1px solid #ccc; border-radius: 4px; font-family: inherit; }
    input[type="text"] { padding: 0.5rem; border: 1px solid #ccc; border-radius: 4px; font-family: inherit; }
    code.pickup-code { display: inline-block; margin-top: 0.25rem; padding: 0.35rem 0.75rem; border: 1px dashed #2e9e63; background: #fff; color: #14532d; font-size: 1.25rem; letter-spacing: 0.12em; font-weight: 700; }
    label { display: block; margin: 0.5rem 0 0.25rem 0; font-size: 0.9rem; color: #444; }
    .actions { margin-top: 0.75rem; display: flex; gap: 0.5rem; }
    .actions a { text-decoration: none; font-size: 0.85rem; padding: 0.3rem 0.6rem; border-radius: 4px; border: 1px solid #0b5ed7; color: #0b5ed7; }
    .actions a.delete { color: #b3261e; border-color: #b3261e; }
    .actions a:hover { opacity: 0.85; }
    .pagination { display: flex; gap: 0.4rem; align-items: center; margin-top: 1.5rem; font-size: 0.9rem; }
    .pagination a { text-decoration: none; padding: 0.25rem 0.6rem; border: 1px solid #ccc; border-radius: 4px; color: #444; }
    .pagination a:hover { background: #f4f4f4; }
    .pagination .disabled { color: #999; border-color: #ddd; }
    .pagination b { color: #0b5ed7; }
    form.delete-form { display: inline; }
    form.delete-form button { background: transparent; border: none; color: #b3261e; cursor: pointer; font-size: 0.85rem; padding: 0; text-decoration: underline; }
    form.delete-form button:hover { color: #7a1a14; }
    input, select, textarea { max-width:100%; padding:.55rem .7rem; border:1px solid #bfd0c5; border-radius:.5rem; background:#fff; }
    table { width:100%; border-collapse:collapse; margin:1rem 0; background:#fff; border:1px solid var(--line); border-radius:.75rem; overflow:hidden; } th, td { text-align:left; padding:.75rem; border-bottom:1px solid var(--line); vertical-align:middle; } th { background:#e8f5ef; color:#285a48; font-size:.8rem; text-transform:uppercase; letter-spacing:.04em; } tr:last-child td { border-bottom:0; }
    footer { max-width:1180px; margin:0 auto; padding:1.5rem; color:var(--muted); font-size:.9rem; }
    @media (max-width:760px) { .navbar { align-items:flex-start; flex-direction:column; } .nav-links { justify-content:flex-start; } .hero { grid-template-columns:1fr; padding-top:4rem; } table { display:block; overflow-x:auto; } }
</style>
