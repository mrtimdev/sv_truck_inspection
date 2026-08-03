(function () {
    const rowCheckboxes = () => Array.from(document.querySelectorAll('.oils-export-row'));

    document.getElementById('selectAllOilsRows')?.addEventListener('change', function () {
        rowCheckboxes().forEach(checkbox => checkbox.checked = this.checked);
    });

    document.addEventListener('change', function (event) {
        if (!event.target.classList.contains('oils-export-row')) return;
        const rows = rowCheckboxes();
        const selectAll = document.getElementById('selectAllOilsRows');
        if (selectAll) {
            selectAll.checked = rows.length > 0 && rows.every(checkbox => checkbox.checked);
            selectAll.indeterminate = rows.some(checkbox => checkbox.checked) && !selectAll.checked;
        }
    });

    window.exportSelectedOilsRows = function (link) {
        const selectedIds = rowCheckboxes()
            .filter(checkbox => checkbox.checked)
            .map(checkbox => checkbox.value);
        if (selectedIds.length === 0) return true;

        const url = new URL(link.href, window.location.origin);
        url.searchParams.delete('truckIds');
        selectedIds.forEach(id => url.searchParams.append('truckIds', id));
        window.location.assign(url.toString());
        return false;
    };
})();
