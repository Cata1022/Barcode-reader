import Main.*


object MyBarcodes extends App {
  val barcodes = readBarcodes("MyBarcodesInput", "MyBarcodesOutput")
  barcodes.foreach((fname, barcode) => println(fname + ": " + barcode) )
}


