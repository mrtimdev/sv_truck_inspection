(() => {
    const form = document.getElementById('report-export-form');
    if (!form) return;
    const scope = document.getElementById('export-scope');
    const selectAll = document.getElementById('select-all-reports');
    const rows = Array.from(document.querySelectorAll('.report-row-checkbox'));
    const count = document.getElementById('export-selection-count');
    const update = () => {
        const selected = rows.filter(row => row.checked).length;
        count.textContent = `${selected} ${selected === 1 ? 'row' : 'rows'} selected`;
        selectAll.checked = rows.length > 0 && selected === rows.length;
        selectAll.indeterminate = selected > 0 && selected < rows.length;
        selectAll.disabled = rows.length === 0;
        form.querySelectorAll('button[type="submit"]').forEach(button => {
            button.disabled = scope.value === 'selected' && selected === 0;
        });
    };
    selectAll.addEventListener('change', () => {
        rows.forEach(row => { row.checked = selectAll.checked; });
        if (selectAll.checked) scope.value = 'selected';
        update();
    });
    rows.forEach(row => row.addEventListener('change', () => {
        if (row.checked) scope.value = 'selected';
        update();
    }));
    scope.addEventListener('change', update);
    form.addEventListener('submit', event => {
        if (scope.value === 'selected' && !rows.some(row => row.checked)) {
            event.preventDefault();
            count.textContent = 'Select at least one row to export.';
        }
    });
    update();
})();
