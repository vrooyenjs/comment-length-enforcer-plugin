# One. Two. Three. Four. Five. Six. Seven.
resource "aws_instance" "web" {
  ami = "ami-123 # A. B. C. D. E. F. G. Not a comment."
  # tflint-ignore: aws_instance_invalid_type
  instance_type = "t3.micro"
  user_data     = <<-EOT
    #!/bin/bash
    # A. B. C. D. E. F. G. This is script text, not a comment.
    echo "${var.greeting}"
  EOT
}
