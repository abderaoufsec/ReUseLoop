<style>
    body { font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; margin: 0; padding: 0; color: #222; }
    header { padding: 1rem 1.5rem; border-bottom: 1px solid #ddd; }
    .brand { font-weight: 700; font-size: 1.25rem; text-decoration: none; color: #0b5ed7; }
    .nav-links { display: flex; gap: 1rem; align-items: center; margin-left: 1.5rem; }
    .nav-links a { text-decoration: none; color: #444; padding: 0.4rem 0.8rem; border-radius: 4px; }
    .nav-links a:hover { background: #f4f4f4; }
    .btn-outline { border: 1px solid #999; background: #fff; padding: 0.35rem 0.75rem; cursor: pointer; border-radius: 4px; font-size: 0.9rem; }
    .btn-outline:hover { background: #f4f4f4; }
    main { max-width: 1100px; margin: 0 auto; padding: 1.5rem; }
    h1 { margin: 0 0 1rem 0; font-size: 1.5rem; }
    .toast { padding: 0.75rem 1rem; border-radius: 4px; margin-bottom: 1rem; font-size: 0.95rem; }
    .toast.success { background: #e7f7ec; border: 1px solid #2e9e63; color: #1b6b3b; }
    .toast.error { background: #fbeaea; border: 1px solid #c94a4a; color: #8b2a2a; }
    .toast.warn { background: #fff7e6; border: 1px solid #d9a400; color: #7a5a00; }
    .toolbar { display: flex; flex-wrap: wrap; gap: 0.75rem; align-items: flex-end; margin-bottom: 1.5rem; border-bottom: 1px solid #ddd; padding-bottom: 1rem; }
    .toolbar form { display: flex; flex-wrap: wrap; gap: 0.5rem; align-items: flex-end; }
    .toolbar input, .toolbar select { padding: 0.5rem 0.75rem; border: 1px solid #ccc; border-radius: 4px; font-size: 0.9rem; }
    .toolbar button { padding: 0.5rem 1rem; border: 1px solid #0b5ed7; background: #0b5ed7; color: #fff; border-radius: 4px; cursor: pointer; font-size: 0.9rem; }
    .toolbar button.secondary { background: #fff; color: #0b5ed7; }
    .toolbar a.btn { padding: 0.5rem 1rem; border: 1px solid #0b5ed7; background: #0b5ed7; color: #fff; border-radius: 4px; text-decoration: none; font-size: 0.9rem; }
    .empty { text-align: center; padding: 3rem; color: #666; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: 1.25rem; }
    .card { border: 1px solid #ddd; border-radius: 8px; padding: 1rem; background: #fff; }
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
    .btn { display: inline-block; padding: 0.5rem 1rem; border: 1px solid #0b5ed7; background: #0b5ed7; color: #fff; border-radius: 4px; text-decoration: none; cursor: pointer; font-size: 0.9rem; }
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
</style>
