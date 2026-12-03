-- A posted sales invoice issues its goods lines FIFO from its warehouse; each goods line keeps the cost
-- of the goods it took, in the accounting currency.

alter table sales_invoices add column warehouse_id bigint;
alter table sales_invoices add constraint fk_sales_invoice_warehouse foreign key (warehouse_id) references warehouses;

alter table sales_invoice_lines add column cost_of_goods numeric(19,2);
