-- Stock reports name the supplier of a lot and the document of every movement.

alter table inventory_lots add column counterparty_id bigint;
alter table inventory_lots add constraint fk_inventory_lot_counterparty foreign key (counterparty_id) references counterparties;
create index idx_inventory_lot_counterparty on inventory_lots (counterparty_id);

update inventory_lots lot
set counterparty_id = invoice.supplier_id
from purchase_invoices invoice
where lot.document_type = 'PurchaseInvoice'
  and lot.document_id = invoice.id;

alter table inventory_movements add column document_label varchar(255);

update inventory_movements movement
set document_label = lot.label
from inventory_lots lot
where movement.lot_id = lot.id
  and movement.source_document_type = lot.document_type
  and movement.source_document_id = lot.document_id;

update inventory_movements movement
set document_label = left('Sales invoice ' || coalesce(invoice.number, '#' || invoice.id) || ', ' || customer.name, 255)
from sales_invoices invoice
join counterparties customer on customer.id = invoice.customer_id
where movement.document_label is null
  and movement.source_document_type = 'SalesInvoice'
  and movement.source_document_id = invoice.id;

update inventory_movements
set document_label = source_document_type || ' #' || source_document_id
where document_label is null;

alter table inventory_movements alter column document_label set not null;
